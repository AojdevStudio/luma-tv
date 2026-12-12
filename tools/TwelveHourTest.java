package dev.luma.tv;

import java.util.*;

public final class TwelveHourTest {
    static void expect(boolean ok,String message){if(!ok)throw new AssertionError(message);System.out.println("ok    "+message);}
    static Date at(int hour,int minute,int second){Calendar c=Calendar.getInstance();c.set(2026,Calendar.DECEMBER,12,hour,minute,second);return c.getTime();}
    static boolean throwsOn(String iso){try{TwelveHour.hour(iso);return false;}catch(RuntimeException e){return true;}}

    public static void main(String[] args){
        expect(TwelveHour.clock(at(0,5,0)).equals("12:05 AM"),"midnight hour reads 12 AM");
        expect(TwelveHour.clock(at(12,0,0)).equals("12:00 PM"),"noon reads 12 PM");
        expect(TwelveHour.clock(at(9,30,0)).equals("9:30 AM"),"morning has no leading zero");
        expect(TwelveHour.clock(at(15,5,0)).equals("3:05 PM"),"afternoon keeps a two-digit minute");
        expect(TwelveHour.clock(at(23,59,0)).equals("11:59 PM"),"last minute of the day reads 11:59 PM");
        expect(TwelveHour.stamp(at(0,0,7)).equals("12:00:07 AM")&&TwelveHour.stamp(at(20,42,5)).equals("8:42:05 PM"),"health stamps keep seconds with AM or PM");

        String[] want={"12 AM","1 AM","2 AM","3 AM","4 AM","5 AM","6 AM","7 AM","8 AM","9 AM","10 AM","11 AM",
                       "12 PM","1 PM","2 PM","3 PM","4 PM","5 PM","6 PM","7 PM","8 PM","9 PM","10 PM","11 PM"};
        for(int h=0;h<24;h++)expect(TwelveHour.hour(String.format(Locale.ROOT,"2026-12-12T%02d:00",h)).equals(want[h]),String.format(Locale.ROOT,"weather slot %02d reads %s",h,want[h]));

        expect(throwsOn("2026-12-12")&&throwsOn("2026-12-12Tab:00")&&throwsOn("2026-12-12T24:00"),"malformed slot times throw so the weather strip keeps its fallback");
    }
}
