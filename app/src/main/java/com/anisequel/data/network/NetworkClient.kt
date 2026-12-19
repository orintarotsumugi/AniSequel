package com.anisequel.data.network

import android.content.Context
import coil.ImageLoader
import coil.decode.ImageDecoderDecoder
import coil.decode.SvgDecoder
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.anisequel.BuildConfig
import com.anisequel.data.repository.AuthRepository
import com.anisequel.data.repository.CoverCacheCeiling
import com.squareup.moshi.Moshi
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.io.File
import java.util.concurrent.TimeUnit

object NetworkClient {

    private const val BASE_URL = "https://graphql.anilist.co/"

    /**
     * The one Moshi for this process.
     *
     * It has two readers now, which is why it is a property rather than a local
     * built inside [buildApiService]: the Retrofit converter reads AniList's
     * answers with it, and `SnapshotStore` writes those same answers to disk and
     * reads them back with it. Two instances would work - Moshi is stateless -
     * but an adapter that can parse a `MediaNode` off the wire and one that can
     * parse it off disk should be the same adapter, or a model change has two
     * places to be right in.
     *
     * No KotlinJsonAdapterFactory: every model in data/model is annotated
     * @JsonClass(generateAdapter = true), so Moshi resolves a generated
     * adapter for each one. The reflective factory was dead weight, and it
     * drags kotlin-reflect into every build that enables R8.
     */
    val json: Moshi = Moshi.Builder()
        .add(String::class.java, FlexibleStringAdapter)
        .build()

    /**
     * The one API service for this process.
     *
     * `createApiService` used to build a fresh `OkHttpClient`, `Retrofit` and
     * `Moshi` on every call, and the app calls it twice on every launch -
     * `MainActivity` builds one for the auth ViewModel and `AppNavigation`
     * builds another for the dashboards. Two clients means two connection pools,
     * two dispatcher thread pools and two DNS caches, and it throws away the
     * whole point of the 60-second keep-alive below: a request made through the
     * second client cannot reuse a connection the first one already has open, so
     * the app pays for a second TLS handshake to AniList on a cold start.
     *
     * Memoised on the repository *identity* rather than on the object being
     * non-null: the service is bound to the `AuthInterceptor` that reads that
     * repository's token, so two different repositories must not share a client.
     * In this app there is only ever one - `AuthRepositoryImpl` is created once
     * in `MainActivity.onCreate` - but a test or a future multi-account build
     * that passed a different one would otherwise silently send the wrong token.
     */
    @Volatile
    private var cachedRepository: AuthRepository? = null

    @Volatile
    private var cachedService: AniListApiService? = null

    @Volatile
    private var cachedClient: OkHttpClient? = null

    private val serviceLock = Any()

    fun createApiService(authRepository: AuthRepository): AniListApiService {
        cachedService?.let { existing ->
            if (cachedRepository === authRepository) return existing
        }

        return synchronized(serviceLock) {
            cachedService?.let { existing ->
                if (cachedRepository === authRepository) return@synchronized existing
            }

            // A previous client pointed at a different repository - or a
            // race lost scenario - would otherwise leak its dispatcher
            // thread pool and keep-alive sockets for the whole session.
            cachedClient?.connectionPool?.evictAll()
            cachedClient?.dispatcher?.executorService?.shutdown()

            val (service, client) = buildApiService(authRepository)
            cachedRepository = authRepository
            cachedService = service
            cachedClient = client
            service
        }
    }

    private fun buildApiService(authRepository: AuthRepository): Pair<AniListApiService, OkHttpClient> {
        val clientBuilder = OkHttpClient.Builder()
            // RateLimitInterceptor first, so it is the *outermost* application
            // interceptor. The comment below has always said the retry has to
            // re-read the token, but the two `addInterceptor` calls were in the
            // opposite order: AuthInterceptor ran first and the retry proceeded
            // *down* the chain from the rate-limit interceptor, so it never
            // passed through AuthInterceptor again. With this order a retried
            // request is re-authorised, which matters after a sign-in refreshes
            // the in-memory token while a request is in flight.
            .addInterceptor(RateLimitInterceptor())
            .addInterceptor(AuthInterceptor(authRepository))
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            // A hard ceiling on the whole call, not on each read. `readTimeout`
            // resets every time a byte arrives, so a server that trickles the
            // body can hold a call - and the spinner - open indefinitely; only a
            // call timeout bounds that. It has to leave room for the rate-limit
            // interceptor's own retry (up to 5s) plus a second attempt, which is
            // why it is comfortably above the 30s read timeout rather than
            // equal to it.
            .callTimeout(90, TimeUnit.SECONDS)
            // Keep-alive for longer than OkHttp's 5s default. The dashboard
            // fires several requests in quick succession, and a connection torn
            // down between two of them means a fresh TLS handshake to AniList
            // each time - the single largest avoidable cost in a burst.
            .connectionPool(ConnectionPool(5, 60, TimeUnit.SECONDS))
            .retryOnConnectionFailure(true)

        // AniList's limiter is per-account, and this app never wants more than a
        // handful of requests in flight at once; the OkHttp default of 64 is
        // there for a server doing bulk fetches. Capping it keeps a burst of
        // poster/detail requests from opening 64 sockets against a host that
        // rate-limits after ~30 requests a minute anyway.
        clientBuilder.dispatcher(Dispatcher().apply { maxRequests = 16 })

        // Body-level logging used to be unconditional, which meant every release
        // build wrote the whole GraphQL request - including the
        // `Authorization: Bearer <anilist token>` header - into logcat, where
        // anyone with `adb logcat` on a connected device could read someone
        // else's AniList session. Debug only now, and redacted even there.
        if (BuildConfig.DEBUG) {
            clientBuilder.addInterceptor(
                HttpLoggingInterceptor().apply {
                    level = HttpLoggingInterceptor.Level.BODY
                    redactHeader("Authorization")
                }
            )
        }

        val okHttpClient = clientBuilder.build()

        val retrofit = Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(json))
            .build()

        return retrofit.create(AniListApiService::class.java) to okHttpClient
    }

    /**
     * The image loader every poster goes through.
     *
     * ## Why this is not the default
     *
     * Coil's default loader keeps a small memory cache and a modest disk cache.
     * This app's screen is essentially a wall of posters - a 476-entry account
     * scrolls past hundreds of 96dp covers - and the default gets them evicted
     * between scrolls, so scrolling back up re-downloads art the app had already
     * fetched. The sizes below are a fraction of the heap rather than a fixed
     * number, because the right number depends on the device.
     *
     * A short crossfade smooths posters appearing and BetterPosters swaps without
     * a hard pop-in, while keeping the transition quick enough to stay out of the
     * way during fast scrolling.
     *
     * ## A saved cover stays saved
     *
     * The disk cache is keyed on the image URL, and AniList includes a content
     * hash in an artwork URL - a title whose cover is replaced gets a new URL
     * rather than new bytes behind the old one. So the cache does exactly what
     * a reader expects: the artwork is kept until AniList changes it, and then
     * the new URL is a miss and the new file is fetched. That is also why moving
     * the directory to `noBackupFilesDir` below matters; a URL-keyed cache that
     * Android empties is not a cache the reader can rely on.
     *
     * `bitmapConfig` is left at the platform default, which is a hardware bitmap
     * on API 26+. Hardware bitmaps are uploaded to the GPU once and drawn as a
     * texture, so scrolling a wall of covers does not re-upload each frame -
     * which is the single biggest GPU cost this screen can have.
     */
    fun createImageLoader(context: Context): ImageLoader =
        ImageLoader.Builder(context)
            .memoryCache {
                MemoryCache.Builder(context)
                    .maxSizePercent(MEMORY_CACHE_PERCENT)
                    .build()
            }
            .diskCache {
                migrateLegacyCoverCache(context)
                // `noBackupFilesDir`, not `cacheDir`.
                //
                // This was `cacheDir/anilist_cover_cache`, and that was the cover
                // bug: everything under `cacheDir` belongs to Android, which
                // deletes it whenever it wants the space back - and "Clear
                // cache" in the system Settings does the same on demand. So the
                // app kept *forgetting* artwork it had already downloaded, and
                // every poster on screen went back to its placeholder and came
                // down the network again, including on a cold start where the
                // reader had not changed anything. Covers are not disposable
                // scratch data; they are the page.
                //
                // `noBackupFilesDir` is private app storage that survives a
                // restart, a cache wipe and an update. It is deliberately not
                // `filesDir`: a hundred megabytes of poster art has no business
                // in a cloud backup, and every one of these files can be
                // re-fetched, so it also must not be restored onto a new phone
                // in place of the current artwork.
                DiskCache.Builder()
                    .directory(context.noBackupFilesDir.resolve("anilist_cover_cache"))
                    .maxSizeBytes(CoverCacheCeiling.readBytes(context))
                    .build()
            }
            .crossfade(180)
            // The image client is deliberately separate from the API's, and its
            // dispatcher is tuned rather than left at OkHttp's defaults.
            //
            // `maxRequestsPerHost` defaults to **5**. A grid or a relation row asks
            // for twelve or more covers from the same AniList CDN host at once, so
            // five of them downloaded while the rest waited - which is exactly the
            // "covers take ages to appear" case, and it gets worse the more the
            // reader scrolls. The API client's own dispatcher does not apply here:
            // Coil builds its client before the first image request.
            //
            // Sixteen per host matches the connection pool rather than opening a
            // new socket for every card, and the 60-second keep-alive keeps those
            // TLS connections warm across a scroll. This is a cover CDN, not the
            // rate-limited GraphQL endpoint - raising it does not spend the API's
            // request budget.
            .okHttpClient {
                OkHttpClient.Builder()
                    .connectionPool(
                        ConnectionPool(IMAGE_MAX_REQUESTS_PER_HOST, 60, TimeUnit.SECONDS)
                    )
                    .dispatcher(
                        Dispatcher().apply {
                            maxRequests = IMAGE_MAX_REQUESTS
                            maxRequestsPerHost = IMAGE_MAX_REQUESTS_PER_HOST
                        }
                    )
                    // A browser-like User-Agent on cover requests. This client had
                    // none, so it sent OkHttp's default `okhttp/4.12.0` - and image
                    // CDNs answer that with a 403 (the same class of rejection Coil
                    // itself documents for hosts that check the UA). The failure was
                    // invisible: the API client has its own interceptors, so only
                    // images went dark, and every `AsyncImage` either showed nothing
                    // or aliased its error painter to the placeholder - a permanent
                    // grey box that reads as "still loading", not "forbidden".
                    .addInterceptor(ImageUserAgentInterceptor)
                    // GIF-provider media requests go through this separate image
                    // client (no AniList credentials), and a redirect on any
                    // provider's media host must not escape that provider's
                    // documented hosts. This is a *network* interceptor because
                    // OkHttp follows a 3xx inside the call chain before application
                    // interceptors see it - only the network layer sees each
                    // redirect response in time to stop it. Other hosts pass
                    // through untouched.
                    .addNetworkInterceptor(GifMediaSafetyInterceptor)
                    .build()
            }
            // No OkHttp response cache here on purpose. Coil's disk cache is
            // keyed on the image URL and already serves repeat loads without a
            // network call, and `respectCacheHeaders(false)` forces every miss
            // to revalidate anyway - so a second cache would add a layer that
            // can never be hit and duplicate 32MB of the covers on disk.
            .respectCacheHeaders(false)
            .components {
                // `ImageDecoderDecoder` is the platform decoder, and it is what
                // decodes *animated* WebP and APNG - not just GIF. AniList bios
                // are full of animated WebP, and without this those render as
                // their first frame with no indication anything is missing, which
                // reads as a broken image rather than a still one.
                //
                // This used to be `if (SDK_INT >= P) { ImageDecoderDecoder }
                // add(GifDecoder)`, because `ImageDecoder` arrived in API 28 and
                // `GifDecoder` was the only animated decoder below it. `minSdk`
                // is 31 now, so the guard could not be false on any device this
                // app installs on and the fallback below it was unreachable. The
                // guard and the fallback are deleted; see AGENTS.md §2, "raising
                // minSdk is a deletion".
                //
                // `coil-gif` is NOT a dependency that can be dropped with them.
                // Both decoders live in that one artifact - removing it makes
                // this line fail to resolve, which is exactly how CI answered a
                // change that tried. What is gone is the unreachable
                // `GifDecoder`: no call site references it any more, so R8 prunes
                // its classes out of the release, while the artifact stays for
                // the decoder that actually runs.
                add(ImageDecoderDecoder.Factory())
                // SVG, because the platform decoder is not a general image decoder:
                // it reads PNG, JPEG, GIF, WebP and HEIF and nothing else, and an
                // `image/svg+xml` response is none of those. Bio banners drawn live by
                // a server arrive as SVG, so without this the parser's centred
                // `ImageBlock` rendered an error placeholder over a picture AniList
                // itself shows.
                //
                // AndroidSVG is a partial implementation of a large specification.
                // Cards that nest `data:` images, `@font-face` fonts or animated WebP
                // inside the SVG may draw incompletely; that is a limit of the decoder,
                // not something this registration can fix, and it is stated rather
                // than discovered by a reader wondering why one banner is missing its
                // text.
                add(SvgDecoder.Factory())
            }
            .build()

    /**
     * Thirty percent of the process heap, up from twenty-five.
     *
     * The Library, the profile favourites and the tier board are all walls of
     * covers; 25% was just short enough that a long scroll evicted the first
     * screenful before the reader scrolled back to it. The extra five points
     * keep that working set resident without taking memory the rest of the
     * screen needs - Coil's cache is bytes of decoded artwork, not a second copy
     * of every image.
     */
    private const val MEMORY_CACHE_PERCENT = 0.30

    /**
     * User-Agent for image requests only. A generic desktop browser string,
     * because the CDNs that reject the bare okhttp agent accept anything that
     * looks like one; deliberately not tied to the app's identity - artwork is
     * public and the API's rate-limiting UA stays separate.
     */
    private const val IMAGE_USER_AGENT =
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Safari/537.36"

    /**
     * Names the image client's UA rewrite rather than inlining the lambda, so
     * the regression test can run a real chain through it without a socket -
     * the bug shipped precisely because nothing could see this header.
     */
    internal object ImageUserAgentInterceptor : Interceptor {
        override fun intercept(chain: Interceptor.Chain): Response =
            chain.proceed(
                chain.request().newBuilder()
                    .header("User-Agent", IMAGE_USER_AGENT)
                    .build()
            )
    }

    // The disk ceiling is no longer a constant here: it is the reader's choice,
    // read once per process from `CoverCacheCeiling` (data/repository, with the
    // reason it is a preferences file and not a DataStore). 256 MB - the value this
    // constant used to hold, and what an install that never opens the page still
    // gets - is the smallest rung there.

    /**
     * Moves the cover directory an older build kept under `cacheDir` into the
     * persistent directory, before Coil opens either one.
     *
     * A rename is atomic and moves no bytes. If the target already exists this
     * build has already started its own cache, so the legacy copy is left alone
     * rather than merged into a journal Coil is entitled to own. A failed rename
     * (a directory Android already reclaimed) simply starts the new cache empty.
     */
    private fun migrateLegacyCoverCache(context: Context) {
        val target = File(context.noBackupFilesDir, "anilist_cover_cache")
        if (target.exists()) return
        val legacy = File(context.cacheDir, "anilist_cover_cache")
        if (legacy.isDirectory) legacy.renameTo(target)
    }

    /**
     * How many covers may decode/fetch at once.
     *
     * OkHttp defaults `maxRequestsPerHost` to 5, which is lower than a single
     * relation row's card count - see the image loader's own note. The connection
     * pool is the same size so every slot has a warm connection to reuse instead of
     * tearing one down between scrolls.
     */
    private const val IMAGE_MAX_REQUESTS = 24
    private const val IMAGE_MAX_REQUESTS_PER_HOST = 16
}
