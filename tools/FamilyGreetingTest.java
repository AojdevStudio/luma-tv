package dev.luma.tv;

import java.util.*;

public final class FamilyGreetingTest {
    static void expect(boolean ok,String message){if(!ok)throw new AssertionError(message);System.out.println("ok    "+message);}

    public static void main(String[] args){
        expect(Arrays.equals(FamilyGreeting.NAMES,new String[]{"Alex","Ashley","Mary","Ossie","Baby A"}),"family names are exactly Alex, Ashley, Mary, Ossie, Baby A");
        List<String> names=Arrays.asList(FamilyGreeting.NAMES);

        Random seeds=new Random(25);
        boolean steady=true,fresh=true,noRepeat=true;
        Map<String,Set<String>> seen=new HashMap<>();
        for(int run=0;run<2000;run++){
            long day=20000+seeds.nextInt(5000);
            String saved=seeds.nextInt(6)==0?(seeds.nextBoolean()?null:"Grandma"):FamilyGreeting.NAMES[seeds.nextInt(FamilyGreeting.NAMES.length)];
            Random random=new Random(seeds.nextLong());
            String same=FamilyGreeting.pick(day,day,saved,random);
            steady&=names.contains(saved)?same.equals(saved):names.contains(same);
            String next=FamilyGreeting.pick(day+1,day,saved,random);
            fresh&=names.contains(next);
            noRepeat&=!next.equals(saved);
            seen.computeIfAbsent(saved,k->new HashSet<>()).add(next);
        }
        expect(steady,"a saved family name stays for the rest of its day");
        expect(fresh,"a new day or an unknown saved name picks one of the five family names");
        expect(noRepeat,"a new day never repeats the previous day's name");
        boolean covered=seen.getOrDefault(null,Collections.emptySet()).size()==FamilyGreeting.NAMES.length;
        for(String name:FamilyGreeting.NAMES)covered&=seen.getOrDefault(name,Collections.emptySet()).size()==FamilyGreeting.NAMES.length-1;
        expect(covered,"seeded new-day picks reach all five names, and every name but yesterday's after a known name");

        expect(FamilyGreeting.usesDailyFamily("Hello")&&FamilyGreeting.usesDailyFamily(" ")&&FamilyGreeting.usesDailyFamily(null)&&!FamilyGreeting.usesDailyFamily("Hi there"),"daily family greeting applies only to the default Hello build");
        expect(FamilyGreeting.format("  Grandma ","Hello","Mary").equals("Hello, Grandma"),"a pinned name overrides the family member of the day");
        expect(FamilyGreeting.format("","Welcome home","Mary").equals("Welcome home"),"a custom build-time greeting overrides the family member of the day");
        expect(FamilyGreeting.format("   ","Hello","Baby A").equals("Hello, Baby A")&&FamilyGreeting.format(null," ","Alex").equals("Hello, Alex"),"the default Hello greets the family member of the day");
    }
}
