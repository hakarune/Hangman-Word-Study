package io.github.hakarune.hangman;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class ListParserTest {

    private static List<String> words(String text) {
        List<String> out = new ArrayList<>();
        for (WordEntry e : ListParser.parse(text)) {
            out.add(e.word);
        }
        return out;
    }

    private static WordEntry first(String text) {
        return ListParser.parse(text).get(0);
    }

    // ---- headers: the unambiguous form ---------------------------------------

    @Test
    public void headerWordOnly() {
        assertEquals(Arrays.asList("cat", "dog"), words("word\ncat\ndog"));
    }

    @Test
    public void headerWordAndDefinition() {
        WordEntry e = first("word,definition\nheart,it pumps blood");
        assertEquals("heart", e.word);
        assertEquals("it pumps blood", e.definition);
    }

    @Test
    public void headerRescuesSingleWordDefinitions() {
        // Without a header "heart,organ" is indistinguishable from two words. This is
        // the case headers exist for, and the shape every language list takes.
        WordEntry e = first("word,definition\nheart,organ");
        assertEquals("heart", e.word);
        assertEquals("organ", e.definition);
        assertEquals(1, ListParser.parse("word,definition\nheart,organ").size());
    }

    @Test
    public void headerWordCategoryDefinition() {
        WordEntry e = first("word,category,definition\nheart,organ,it pumps blood");
        assertEquals("heart", e.word);
        assertEquals("organ", e.category);
        assertEquals("it pumps blood", e.definition);
    }

    @Test
    public void headerColumnsMayBeInAnyOrder() {
        WordEntry e = first("definition,word\nit pumps blood,heart");
        assertEquals("heart", e.word);
        assertEquals("it pumps blood", e.definition);
    }

    @Test
    public void headerAliasesAreAccepted() {
        WordEntry e = first("term,translation\nrojo,red");
        assertEquals("rojo", e.word);
        assertEquals("red", e.definition);
    }

    @Test
    public void headerWordAndCategoryOnly() {
        WordEntry e = first("word,category\nheart,organ");
        assertEquals("organ", e.category);
        assertEquals("", e.definition);
    }

    @Test
    public void aRowOfDataIsNotMistakenForAHeader() {
        // "word" is itself a word; a list starting with it must not lose its first row.
        assertEquals(Arrays.asList("word", "letter"), words("word,letter"));
    }

    @Test
    public void unknownColumnNameMeansItIsNotAHeader() {
        assertEquals(Arrays.asList("cat", "banana"), words("cat,banana"));
    }

    @Test
    public void wordOnlyHeaderStillSplitsCommas() {
        assertEquals(Arrays.asList("cat", "dog", "bird"), words("word\ncat, dog, bird"));
    }

    // ---- headerless fallback --------------------------------------------------

    @Test
    public void oneWordPerLine() {
        assertEquals(Arrays.asList("cat", "dog", "bird"), words("cat\ndog\nbird\n"));
    }

    @Test
    public void commasSeparateWordsOnOneLine() {
        assertEquals(Arrays.asList("cat", "dog", "bird"), words("cat, dog, bird"));
    }

    @Test
    public void proseSecondFieldIsReadAsADefinition() {
        WordEntry e = first("cat,a small furry pet\ndog,a loyal animal");
        assertEquals("cat", e.word);
        assertEquals("a small furry pet", e.definition);
    }

    // ---- CSV mechanics --------------------------------------------------------

    @Test
    public void quotedFieldKeepsItsComma() {
        WordEntry e = first("word,definition\nheart,\"it pumps blood, always\"");
        assertEquals("it pumps blood, always", e.definition);
    }

    @Test
    public void doubledQuotesBecomeOneQuote() {
        WordEntry e = first("word,definition\ncat,\"a \"\"small\"\" pet\"");
        assertEquals("a \"small\" pet", e.definition);
    }

    @Test
    public void tabsWinOverCommas() {
        WordEntry e = first("heart\tit pumps blood, always");
        assertEquals("it pumps blood, always", e.definition);
    }

    @Test
    public void csvWithCommasInDefinitionsRoundTrips() {
        // This is what export produces; it must survive being read back.
        List<WordEntry> original = ListParser.parse(
                "word,definition\nheart,\"it pumps blood, always\"\nlung,you breathe with it");
        List<WordEntry> again = ListParser.parse(ListParser.toCsv(original));
        assertEquals(original, again);
    }

    @Test
    public void categoriesSurviveARoundTrip() {
        List<WordEntry> original = ListParser.parse(
                "word,category,definition\nheart,organ,it pumps blood");
        assertEquals(original, ListParser.parse(ListParser.toCsv(original)));
    }

    @Test
    public void exportWritesAHeader() {
        assertTrue(ListParser.toCsv(ListParser.parse("cat\ndog")).startsWith("word\n"));
    }

    // ---- cleaning -------------------------------------------------------------

    @Test
    public void trimsSpacesAndLowercases() {
        assertEquals(Arrays.asList("cat", "dog"), words("  CAT  \n\tDog \n"));
    }

    @Test
    public void keepsHyphensAndApostrophes() {
        assertEquals(Arrays.asList("mother-in-law", "aren't"), words("mother-in-law\naren't"));
    }

    @Test
    public void stripsOtherPunctuation() {
        assertEquals(Arrays.asList("cat", "dog"), words("cat!\n(dog)"));
    }

    @Test
    public void collapsesInternalWhitespace() {
        assertEquals(Arrays.asList("bird's eye"), words("bird's    eye\n"));
    }

    @Test
    public void skipsBlankLinesAndComments() {
        assertEquals(Arrays.asList("cat"), words("# a note\n\n   \ncat\n"));
    }

    @Test
    public void dropsEntriesThatAreOnlyPunctuation() {
        assertEquals(Arrays.asList("cat"), words("cat\n---\n'''\n"));
    }

    @Test
    public void duplicateKeepsFirstButFillsBlanks() {
        List<WordEntry> e = ListParser.parse(
                "word,category,definition\ncat,,a small pet\ncat,animal,something else");
        assertEquals(1, e.size());
        assertEquals("a small pet", e.get(0).definition);
        assertEquals("animal", e.get(0).category);
    }

    @Test
    public void emptyInputYieldsNothing() {
        assertTrue(ListParser.parse("").isEmpty());
        assertTrue(ListParser.parse(null).isEmpty());
    }
}
