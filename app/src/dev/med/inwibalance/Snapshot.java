package dev.med.inwibalance;

import android.content.SharedPreferences;

/** Last balance read from Win. Bytes and seconds, as the API reports them. */
final class Snapshot {
    long dataRest, dataTotal, secRest, secTotal;
    boolean dataUnlimited, callsUnlimited;
    long at;

    boolean isLow() {
        if (dataUnlimited || dataTotal <= 0) return false;
        return dataRest < Math.min(10_000_000_000L, dataTotal / 5);
    }

    void save(SharedPreferences.Editor e) {
        e.putLong("dr", dataRest).putLong("dt", dataTotal).putLong("sr", secRest).putLong("st", secTotal)
         .putBoolean("du", dataUnlimited).putBoolean("cu", callsUnlimited).putLong("at", at);
    }

    static Snapshot load(SharedPreferences p) {
        if (!p.contains("at")) return null;
        Snapshot s = new Snapshot();
        s.dataRest = p.getLong("dr", 0); s.dataTotal = p.getLong("dt", 0);
        s.secRest = p.getLong("sr", 0); s.secTotal = p.getLong("st", 0);
        s.dataUnlimited = p.getBoolean("du", false); s.callsUnlimited = p.getBoolean("cu", false);
        s.at = p.getLong("at", 0);
        return s;
    }
}
