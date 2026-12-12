package dev.luma.tv;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** 12-hour AM/PM times for every clock the viewer reads. Plain Java so tools/TwelveHourTest.java runs it on a computer. */
final class TwelveHour {
    private TwelveHour() {}

    static String clock(Date at) { return new SimpleDateFormat("h:mm a", Locale.US).format(at); }

    static String stamp(Date at) { return new SimpleDateFormat("h:mm:ss a", Locale.US).format(at); }

    /** The hour of an Open-Meteo local time such as 2026-12-12T15:00, as 3 PM. */
    static String hour(String isoLocal) {
        int h = Integer.parseInt(isoLocal.substring(11, 13));
        if (h < 0 || h > 23) throw new IllegalArgumentException("Hour out of range: " + isoLocal);
        return (h % 12 == 0 ? 12 : h % 12) + (h < 12 ? " AM" : " PM");
    }
}
