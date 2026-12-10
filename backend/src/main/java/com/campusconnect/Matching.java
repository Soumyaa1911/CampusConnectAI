package com.campusconnect;
import java.util.*;
public final class Matching {
 private Matching(){}
 static Set<String> words(String input){var words=new HashSet<>(Arrays.asList(input.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+"," ").trim().split("\\s+")));words.removeAll(Set.of("","a","an","the","of","in","at","my","and","near"));return words;}
 static double similarity(String a,String b){var x=words(a);var y=words(b);if(x.isEmpty()||y.isEmpty())return 0;var union=new HashSet<>(x);union.addAll(y);x.retainAll(y);return (double)x.size()/union.size();}
 public record Score(int score,String reasons){}
 public static Score compare(Complaint c,FoundItem f){double t=similarity(c.title,f.title),d=similarity(c.description,f.description),l=similarity(c.location,f.location);return new Score((int)Math.round(100*(.5*t+.3*d+.2*l)),String.format(Locale.ROOT,"Title %d%% · Description %d%% · Location %d%%",Math.round(t*100),Math.round(d*100),Math.round(l*100)));}
}
