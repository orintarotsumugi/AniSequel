package com.anisequel.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.anisequel.data.model.DantotsuUser
import com.anisequel.data.security.KeystoreTokenCipher
import com.anisequel.data.security.TokenCipher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.security.MessageDigest

private val Context.dantotsuCommentsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "anisequel_dantotsu_comments_prefs"
)

data class CachedDantotsuSession(
    val authToken: String,
    val anilistTokenHash: String,
    val issuedAtMillis: Long,
    val user: DantotsuUser
)

interface DantotsuSessionStorage {
    val rulesAcceptedFlow: Flow<Boolean>
    suspend fun hasAcceptedRules(): Boolean
    suspend fun setRulesAccepted(accepted: Boolean = true)
    suspend fun readSession(): CachedDantotsuSession?
    suspend fun saveSession(session: CachedDantotsuSession)
    suspend fun clearSession()
}

/**
 * Encrypted local store for the Dantotsu Comment DB session token (6-day lifetime)
 * and the community-rules acceptance flag.
 */
class DantotsuCommentsSessionStore(
    private val context: Context,
    private val cipher: TokenCipher = KeystoreTokenCipher(KEYSTORE_ALIAS)
) : DantotsuSessionStorage {

    private object Keys {
        val AUTH_TOKEN_ENCRYPTED = stringPreferencesKey("dantotsu_auth_token_encrypted")
        val ANILIST_TOKEN_HASH = stringPreferencesKey("dantotsu_anilist_token_hash")
        val ISSUED_AT_MILLIS = longPreferencesKey("dantotsu_issued_at_millis")
        val USER_ID = stringPreferencesKey("dantotsu_user_id")
        val USERNAME = stringPreferencesKey("dantotsu_username")
        val AVATAR_URL = stringPreferencesKey("dantotsu_avatar_url")
        val IS_BANNED = booleanPreferencesKey("dantotsu_is_banned")
        val IS_MOD = booleanPreferencesKey("dantotsu_is_mod")
        val IS_ADMIN = booleanPreferencesKey("dantotsu_is_admin")
        val TOTAL_VOTES = intPreferencesKey("dantotsu_total_votes")
        val WARNINGS = intPreferencesKey("dantotsu_warnings")
        val RULES_ACCEPTED = booleanPreferencesKey("dantotsu_rules_accepted")
    }

    override val rulesAcceptedFlow: Flow<Boolean> = context.dantotsuCommentsDataStore.data
        .map { prefs -> prefs[Keys.RULES_ACCEPTED] == true }

    override suspend fun hasAcceptedRules(): Boolean = rulesAcceptedFlow.first()

    override suspend fun setRulesAccepted(accepted: Boolean) {
        context.dantotsuCommentsDataStore.edit { prefs ->
            prefs[Keys.RULES_ACCEPTED] = accepted
        }
    }

    override suspend fun readSession(): CachedDantotsuSession? = withContext(Dispatchers.IO) {
        val prefs = context.dantotsuCommentsDataStore.data.first()
        val encrypted = prefs[Keys.AUTH_TOKEN_ENCRYPTED]?.takeIf { it.isNotBlank() } ?: return@withContext null
        val authToken = cipher.decrypt(encrypted)?.takeIf { it.isNotBlank() }
        if (authToken == null) {
            clearSession()
            return@withContext null
        }
        val anilistHash = prefs[Keys.ANILIST_TOKEN_HASH]?.takeIf { it.isNotBlank() }
        if (anilistHash == null) {
            clearSession()
            return@withContext null
        }
        val userId = prefs[Keys.USER_ID]?.takeIf { it.isNotBlank() }
        if (userId == null) {
            clearSession()
            return@withContext null
        }
        val issuedAt = prefs[Keys.ISSUED_AT_MILLIS] ?: 0L
        CachedDantotsuSession(
            authToken = authToken,
            anilistTokenHash = anilistHash,
            issuedAtMillis = issuedAt,
            user = DantotsuUser(
                userId = userId,
                username = prefs[Keys.USERNAME].orEmpty(),
                profilePictureUrl = prefs[Keys.AVATAR_URL],
                isBanned = prefs[Keys.IS_BANNED] == true,
                isMod = prefs[Keys.IS_MOD] == true,
                isAdmin = prefs[Keys.IS_ADMIN] == true,
                totalVotes = prefs[Keys.TOTAL_VOTES] ?: 0,
                warnings = prefs[Keys.WARNINGS] ?: 0
            )
        )
    }

    override suspend fun saveSession(session: CachedDantotsuSession) {
        val encrypted = withContext(Dispatchers.IO) { cipher.encrypt(session.authToken) }
        context.dantotsuCommentsDataStore.edit { prefs ->
            prefs[Keys.AUTH_TOKEN_ENCRYPTED] = encrypted
            prefs[Keys.ANILIST_TOKEN_HASH] = session.anilistTokenHash
            prefs[Keys.ISSUED_AT_MILLIS] = session.issuedAtMillis
            prefs[Keys.USER_ID] = session.user.userId
            prefs[Keys.USERNAME] = session.user.username
            if (session.user.profilePictureUrl != null) {
                prefs[Keys.AVATAR_URL] = session.user.profilePictureUrl
            } else {
                prefs.remove(Keys.AVATAR_URL)
            }
            prefs[Keys.IS_BANNED] = session.user.isBanned
            prefs[Keys.IS_MOD] = session.user.isMod
            prefs[Keys.IS_ADMIN] = session.user.isAdmin
            prefs[Keys.TOTAL_VOTES] = session.user.totalVotes
            prefs[Keys.WARNINGS] = session.user.warnings
        }
    }

    override suspend fun clearSession() {
        context.dantotsuCommentsDataStore.edit { prefs ->
            prefs.remove(Keys.AUTH_TOKEN_ENCRYPTED)
            prefs.remove(Keys.ANILIST_TOKEN_HASH)
            prefs.remove(Keys.ISSUED_AT_MILLIS)
            prefs.remove(Keys.USER_ID)
            prefs.remove(Keys.USERNAME)
            prefs.remove(Keys.AVATAR_URL)
            prefs.remove(Keys.IS_BANNED)
            prefs.remove(Keys.IS_MOD)
            prefs.remove(Keys.IS_ADMIN)
            prefs.remove(Keys.TOTAL_VOTES)
            prefs.remove(Keys.WARNINGS)
        }
    }

    companion object {
        const val KEYSTORE_ALIAS = "anisequel_dantotsu_comments_key"

        fun tokenHash(anilistToken: String): String {
            val digest = MessageDigest.getInstance("SHA-256")
                .digest(anilistToken.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }
    }
}
