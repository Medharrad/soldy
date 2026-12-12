package dev.med.inwibalance;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;

/** Talks to inwi's own API (api.win.ma) on the user's behalf. Nothing else leaves the phone. */
final class Api {
    static final class AuthException extends Exception { AuthException(String m) { super(m); } }
    static final class NetException extends Exception { NetException(String m) { super(m); } }

    private static final String BASE = "https://api.win.ma/api/";

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("state", Context.MODE_PRIVATE); }

    static boolean signedIn(Context c) {
        SharedPreferences p = prefs(c);
        return p.contains("refresh") || Creds.has(c);
    }

    /** Sign in with the Win email and password. Saves the keys; saves the password encrypted for silent re-login. */
    static void signIn(Context c, String email, String password) throws AuthException, NetException {
        JSONObject body = new JSONObject();
        try { body.put("email", email.trim()); body.put("password", password); } catch (Exception ignored) { }
        Resp r = http("POST", "v1/auth/login", null, body.toString(), "application/json");
        if (r.code == 400 || r.code == 401 || r.code == 403 || r.code == 404) throw new AuthException("wrong email or password");
        if (r.code == 429) throw new NetException("too many attempts");
        if (r.code != 200) throw new NetException("login " + r.code);
        if (!saveKeys(prefs(c), r.body, null)) throw new NetException("unexpected login reply");
        Creds.save(c, email.trim(), password);
        prefs(c).edit().remove("sub").apply();
    }

    static void signOut(Context c) {
        prefs(c).edit().clear().apply();
        Creds.clear(c);
    }

    /** Fetch a fresh snapshot. Throws AuthException when the user has to sign in again. */
    static Snapshot fetch(Context c) throws AuthException, NetException {
        SharedPreferences p = prefs(c);
        // Reuse the access key until shortly before it expires (Win issues 7-day keys): the login endpoints
        // rate-limit (429) when called often, the balance endpoint does not.
        String access = p.getLong("accessExp", 0) > System.currentTimeMillis() ? p.getString("access", null) : null;
        if (access == null) access = renew(c, p);

        String sub = p.getString("sub", null);
        if (sub == null) sub = activeLine(access);
        if (sub == null) throw new NetException("no active line");
        p.edit().putString("sub", sub).apply();

        Resp d = http("GET", "v1/dashboard/" + sub, access, null, null);
        if (d.code == 401) {                     // key revoked early: renew once
            p.edit().remove("access").apply();
            access = renew(c, p);
            d = http("GET", "v1/dashboard/" + sub, access, null, null);
            if (d.code == 401) throw new AuthException("session rejected");
        }
        if (d.code != 200) throw new NetException("dashboard " + d.code);
        Snapshot s = parse(d.body);
        s.at = System.currentTimeMillis();
        SharedPreferences.Editor e = p.edit(); s.save(e); e.apply();
        return s;
    }

    /** New access key from the refresh key; if that is gone, sign in again with the saved password. */
    private static String renew(Context c, SharedPreferences p) throws AuthException, NetException {
        String refresh = p.getString("refresh", null);
        if (refresh != null) {
            Resp r = http("POST", "v1/auth/refresh-token", null, "refreshToken=" + enc(refresh), "application/x-www-form-urlencoded");
            if (r.code == 200 && saveKeys(p, r.body, refresh)) return p.getString("access", null);
            if (r.code != 400 && r.code != 401) throw new NetException("refresh " + r.code);
        }
        String[] cr = Creds.load(c);
        if (cr == null) throw new AuthException("signed out");
        signIn(c, cr[0], cr[1]);
        return p.getString("access", null);
    }

    /** Find accessToken / refreshToken / expiresIn anywhere in the reply and store them. */
    private static boolean saveKeys(SharedPreferences p, String body, String oldRefresh) {
        try {
            JSONObject t = findTokens(new JSONObject(body));
            if (t == null) return false;
            long exp = System.currentTimeMillis() + Math.max(600, t.optLong("expiresIn", 3600) - 3600) * 1000L;
            p.edit().putString("access", t.getString("accessToken"))
                    .putString("refresh", t.optString("refreshToken", oldRefresh))
                    .putLong("accessExp", exp).apply();
            return true;
        } catch (Exception e) { return false; }
    }

    private static JSONObject findTokens(JSONObject o) {
        if (o.has("accessToken")) return o;
        for (Iterator<String> it = o.keys(); it.hasNext(); ) {
            Object v = o.opt(it.next());
            if (v instanceof JSONObject) { JSONObject f = findTokens((JSONObject) v); if (f != null) return f; }
        }
        return null;
    }

    static Snapshot parse(String body) throws NetException {
        try {
            JSONArray a = new JSONObject(body).getJSONObject("offerDetail").getJSONObject("data").getJSONArray("assets");
            Snapshot s = new Snapshot();
            for (int i = 0; i < a.length(); i++) {
                JSONObject b = a.getJSONObject(i).getJSONObject("balance");
                String unit = b.optString("restUnit");
                long rest = (long) b.optDouble("restValue", 0), def = (long) b.optDouble("defaultValue", 0);
                boolean unl = b.optBoolean("unlimited", false);
                if (unit.equals("BYTE")) { if (def > 0 || unl) { s.dataRest += rest; s.dataTotal += def; s.dataUnlimited |= unl; } }
                else if (unit.equals("SECOND")) { if (def > 0 || unl) { s.secRest += rest; s.secTotal += def; s.callsUnlimited |= unl; } }
            }
            return s;
        } catch (Exception e) { throw new NetException("unexpected reply"); }
    }

    /** The account's main active line (the user can have suspended or old lines too). */
    private static String activeLine(String access) throws NetException {
        Resp r = http("GET", "v2/subscriptions", access, null, null);
        if (r.code != 200) throw new NetException("lines " + r.code);
        try {
            JSONArray a = new JSONArray(r.body);
            String any = null;
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                if (!"ACTIVE".equals(o.optString("status"))) continue;
                if (o.optBoolean("principleLine")) return o.getString("id");
                if (any == null) any = o.getString("id");
            }
            return any;
        } catch (Exception e) { throw new NetException("unexpected lines reply"); }
    }

    // ---- http ----------------------------------------------------------------------------

    private static final class Resp { int code; String body; }

    private static Resp http(String method, String path, String bearer, String body, String type) throws NetException {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(BASE + path).openConnection();
            c.setRequestMethod(method);
            c.setConnectTimeout(10_000); c.setReadTimeout(15_000);
            c.setRequestProperty("Channel", "android");
            c.setRequestProperty("Accept-Language", "fr");
            c.setRequestProperty("Accept", "application/json");
            c.setRequestProperty("User-Agent", "InwiBalanceWidget/1.1");
            if (bearer != null) c.setRequestProperty("Authorization", "Bearer " + bearer);
            if (body != null) {
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", type);
                try (OutputStream o = c.getOutputStream()) { o.write(body.getBytes(StandardCharsets.UTF_8)); }
            }
            Resp r = new Resp();
            r.code = c.getResponseCode();
            InputStream in = r.code >= 400 ? c.getErrorStream() : c.getInputStream();
            r.body = in == null ? "" : readAll(in);
            android.util.Log.i("InwiBalance", method + " " + path.replaceAll("/[0-9A-Za-z]{15,}", "/<id>") + " -> " + r.code);
            return r;
        } catch (java.io.IOException e) { throw new NetException(e.getClass().getSimpleName());
        } finally { if (c != null) c.disconnect(); }
    }

    private static String readAll(InputStream in) throws java.io.IOException {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[8192]; int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        return bo.toString("UTF-8");
    }

    private static String enc(String s) { try { return URLEncoder.encode(s, "UTF-8"); } catch (Exception e) { return s; } }
}
