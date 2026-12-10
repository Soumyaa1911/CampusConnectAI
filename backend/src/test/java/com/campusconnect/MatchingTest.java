package com.campusconnect;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class MatchingTest {
 @Test void normalizesPunctuationCaseAndWhitespace(){assertEquals(1.0,Matching.similarity("Blue,   Backpack","blue backpack"));}
 @Test void titleDescriptionAndLocationAffectScore(){Complaint c=new Complaint();c.title="Blue backpack";c.description="black zip";c.location="library";FoundItem f=new FoundItem();f.title="BLUE BACKPACK";f.description="black zip";f.location="Library";assertEquals(100,Matching.compare(c,f).score());f.location="canteen";assertEquals(80,Matching.compare(c,f).score());f.title="keys";f.description="metal";assertEquals(0,Matching.compare(c,f).score());}
}
