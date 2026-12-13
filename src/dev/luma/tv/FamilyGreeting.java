package dev.luma.tv;

import java.util.Arrays;
import java.util.Random;

/** Home greets one family member per local day. Plain Java so it runs on Fire OS 6 (API 25) and on the JVM. */
final class FamilyGreeting {
    static final String[] NAMES={"Alex","Ashley","Mary","Ossie","Baby A"};

    private FamilyGreeting(){}

    /** Keeps the saved name for the rest of its day, so Home does not flicker on redraw. A new day picks a name
     *  that differs from the last one. */
    static String pick(long day,long savedDay,String savedName,Random random){
        int saved=Arrays.asList(NAMES).indexOf(savedName);
        if(saved>=0&&savedDay==day)return savedName;
        if(saved<0)return NAMES[random.nextInt(NAMES.length)];
        int next=random.nextInt(NAMES.length-1);
        return NAMES[next>=saved?next+1:next];
    }

    /** True when the build uses the default "Hello" greeting rather than a custom build-time greeting. */
    static boolean usesDailyFamily(String baseGreeting){
        return baseGreeting==null||baseGreeting.trim().isEmpty()||baseGreeting.trim().equals("Hello");
    }

    /** A pinned name wins, then a custom build-time greeting, then the family member of the day. */
    static String format(String customName,String baseGreeting,String dailyName){
        if(customName!=null&&!customName.trim().isEmpty())return "Hello, "+customName.trim();
        if(!usesDailyFamily(baseGreeting))return baseGreeting.trim();
        return "Hello, "+dailyName;
    }
}
