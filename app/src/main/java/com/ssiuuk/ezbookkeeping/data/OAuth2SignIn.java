package com.ssiuuk.ezbookkeeping.data;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.util.Base64;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.UUID;

/**
 * A sign-in through the server's OAuth 2.0 / OIDC provider (such as Pocket ID), in the system browser.
 *
 * <p>The server sends the result back to ezbookkeeping://oauth2_callback. Another app could claim that
 * address too, so the app sends the server a hash of a secret it keeps (as in PKCE), and the server only
 * accepts the result together with that secret.</p>
 */
public final class OAuth2SignIn {
    public static final String CALLBACK_SCHEME = "ezbookkeeping";
    public static final String CALLBACK_HOST = "oauth2_callback";

    private static final String PREFS = "oauth2_sign_in";
    private static final String KEY_SERVER = "server";
    private static final String KEY_SESSION = "session";
    private static final String KEY_VERIFIER = "verifier";
    private static final String KEY_STARTED = "started";
    private static final String KEY_PROVIDER = "provider";
    /** The server forgets a sign-in after 5 minutes by default; allow a slow passkey prompt on top. */
    private static final long MAX_AGE_MILLIS = 15 * 60 * 1000L;

    public final String serverUrl;
    public final String clientSessionId;
    public final String verifier;
    /** The provider's name as the sign-in button showed it, such as Pocket ID */
    public final String providerName;

    private OAuth2SignIn(String serverUrl, String clientSessionId, String verifier, String providerName) {
        this.serverUrl = serverUrl;
        this.clientSessionId = clientSessionId;
        this.verifier = verifier;
        this.providerName = providerName;
    }

    /** Starts a sign-in to this server, replacing any unfinished one, and returns the page to open. */
    public static Uri start(Context context, String serverUrl, String providerName) {
        byte[] secret = new byte[32];
        new SecureRandom().nextBytes(secret);
        String verifier = base64Url(secret);
        String clientSessionId = UUID.randomUUID().toString();

        prefs(context).edit()
            .putString(KEY_SERVER, serverUrl)
            .putString(KEY_SESSION, clientSessionId)
            .putString(KEY_VERIFIER, verifier)
            .putLong(KEY_STARTED, System.currentTimeMillis())
            .putString(KEY_PROVIDER, providerName)
            .apply();

        return Uri.parse(serverUrl + "/oauth2/login").buildUpon()
            .appendQueryParameter("platform", "app")
            .appendQueryParameter("client_session_id", clientSessionId)
            .appendQueryParameter("app_challenge", challenge(verifier))
            .build();
    }

    /** Whether the address is the server's answer to a sign-in. */
    public static boolean isCallback(Uri uri) {
        return uri != null && CALLBACK_SCHEME.equals(uri.getScheme()) && CALLBACK_HOST.equals(uri.getHost());
    }

    /** The sign-in this answer belongs to, once: null if the app didn't start it, or it's too old. */
    public static OAuth2SignIn finish(Context context, Uri callback) {
        SharedPreferences prefs = prefs(context);
        String clientSessionId = prefs.getString(KEY_SESSION, null);
        String serverUrl = prefs.getString(KEY_SERVER, null);
        String verifier = prefs.getString(KEY_VERIFIER, null);
        long started = prefs.getLong(KEY_STARTED, 0);
        String providerName = prefs.getString(KEY_PROVIDER, "OpenID Connect");

        if (clientSessionId == null || !clientSessionId.equals(callback.getQueryParameter("clientSessionId"))) {
            return null;
        }

        prefs.edit().clear().apply();

        if (System.currentTimeMillis() - started > MAX_AGE_MILLIS) {
            return null;
        }

        return new OAuth2SignIn(serverUrl, clientSessionId, verifier, providerName);
    }

    /** base64url(SHA-256(verifier)), PKCE's S256 */
    static String challenge(String verifier) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return base64Url(digest.digest(verifier.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static String base64Url(byte[] bytes) {
        return Base64.encodeToString(bytes, Base64.URL_SAFE | Base64.NO_PADDING | Base64.NO_WRAP);
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
