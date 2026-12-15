package com.aurora.studio.plus.util;

import java.text.DecimalFormat;
import java.text.SimpleDateFormat;
import java.util.Date;

/**
 * 时间与数字格式化。
 */
public final class TimeUtil {

    private static final long SECOND = 1000L;
    private static final long MINUTE = 60L * SECOND;
    private static final long HOUR = 60L * MINUTE;
    private static final long DAY = 24L * HOUR;

    private TimeUtil() {
    }

    /** 把毫秒差格式化为 "2天3小时" 这种可读文本。 */
    public static String duration(long millis) {
        if (millis <= 0L) {
            return "0秒";
        }
        StringBuilder builder = new StringBuilder();
        long days = millis / DAY;
        long hours = (millis % DAY) / HOUR;
        long minutes = (millis % HOUR) / MINUTE;
        long seconds = (millis % MINUTE) / SECOND;

        if (days > 0) {
            builder.append(days).append("天");
        }
        if (hours > 0) {
            builder.append(hours).append("小时");
        }
        if (days == 0 && minutes > 0) {
            builder.append(minutes).append("分钟");
        }
        if (days == 0 && hours == 0 && minutes == 0) {
            builder.append(seconds).append("秒");
        }
        return builder.toString();
    }

    public static String dateTime(long epochMillis) {
        return new SimpleDateFormat("MM-dd HH:mm").format(new Date(epochMillis));
    }

    public static String date(long epochMillis) {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date(epochMillis));
    }
}
