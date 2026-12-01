package io.github.hakarune.hangman;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.Locale;

/** The script-to-voice mapping is pure logic, so it is pinned here rather than on a device. */
public class SpeechLocaleTest {

    @Test
    public void cyrillicPicksRussian() {
        assertEquals("ru", Speech.localeFor("кошка").getLanguage());
    }

    @Test
    public void hiraganaAndKatakanaPickJapanese() {
        assertEquals(Locale.JAPANESE.getLanguage(), Speech.localeFor("ねこ").getLanguage());
        assertEquals(Locale.JAPANESE.getLanguage(), Speech.localeFor("ネコ").getLanguage());
    }

    @Test
    public void hanPicksChinese() {
        assertEquals(Locale.CHINESE.getLanguage(), Speech.localeFor("猫").getLanguage());
    }

    @Test
    public void hangulPicksKorean() {
        assertEquals(Locale.KOREAN.getLanguage(), Speech.localeFor("고양이").getLanguage());
    }

    @Test
    public void latinFallsBackToTheDeviceLocale() {
        assertEquals(Locale.getDefault().getLanguage(), Speech.localeFor("cat").getLanguage());
    }

    @Test
    public void leadingPunctuationIsSkipped() {
        assertEquals("ru", Speech.localeFor("— кошка").getLanguage());
    }

    @Test
    public void onlyTheFirstLetterDecides() {
        // A Chinese clue that mentions an English word must not switch voice midway.
        assertEquals(Locale.CHINESE.getLanguage(),
                Speech.localeFor("猫 means cat").getLanguage());
    }
}
