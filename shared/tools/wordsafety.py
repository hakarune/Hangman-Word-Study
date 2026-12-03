#!/usr/bin/env python3
"""What the built-in word lists and definitions must not contain.

This app is used by children - the sight-word list exists because a five-year-old
is learning from it - so the lists it ships with stay clear of sexual content,
slurs, and adult subject matter. The dictionary this is built from has no such
limits: it is a complete record of English, and shipping it unfiltered put
definitions about sex and anatomy in front of a kindergartener.

Two separate checks, because the risk is different:

* blocked_word   - the headword itself. Matched whole, never as a fragment, so
                   "grass" survives a rule about a three-letter word inside it.
* blocked_text   - the definition. Matched on word boundaries, and deliberately
                   broader: a harmless word with an explicit gloss is still an
                   explicit thing to show a child, and there is usually a cleaner
                   sense to fall back on.

This is for the BUILT-IN lists only. Anyone who wants the unfiltered dictionary
can import their own list - that is their decision to make for their own device,
and nothing here touches imported lists.

The bias is deliberately towards removing too much. A missing word costs a player
nothing; the other kind of mistake is the one that matters.
"""

import re

# Headwords dropped outright. Whole-word matches, so "ass" goes but "class",
# "grass" and "passage" stay. The donkey is collateral damage and that is fine.
BLOCKED_WORDS = {
    "anal", "anus", "arse", "ass", "balls", "bastard", "bitch", "bollocks",
    "boob", "boobs", "bugger", "bukkake", "bum", "cock", "coitus", "condom",
    "crap", "cum", "cunt", "dick", "dildo", "dyke", "ejaculate", "ejaculation",
    "erection", "erotic", "erotica", "fag", "faggot", "fanny", "fellatio",
    "fetish", "foreskin", "fornicate", "fornication", "fuck", "gay", "genital",
    "genitalia", "genitals", "gonorrhea", "gonorrhoea", "harlot", "hermaphrodite",
    "heterosexual", "homosexual", "homosexuality", "hooker", "horny", "incest",
    "intercourse", "jism", "jizz", "kike", "lesbian", "lewd", "libido", "loins",
    "lust", "masturbate", "masturbation", "molest", "molestation", "nigger",
    "nipple", "nipples", "nude", "nudity", "orgasm", "orgy", "paedophile",
    "pedophile", "penis", "phallus", "piss", "porn", "pornography", "prick",
    "prostitute", "prostitution", "pube", "pubes", "pubic", "queer", "rape",
    "rapist", "rectum", "scrotum", "semen", "sex", "sexes", "sexism", "sexist",
    "sexual", "sexuality", "sexually", "sexy", "shag", "shit", "slut", "sodomy", "sperm",
    "spunk", "syphilis", "testes", "testicle", "testicles", "testis", "tit",
    "tits", "transgender", "transsexual", "transvestite", "turd", "twat",
    "vagina", "venereal", "virginity", "vulva", "wank", "whore", "willy",
    # Adult subject matter that is not sexual but is not for a children's game.
    "abortion", "bestiality", "brothel", "castrate", "castration", "cocaine",
    "crack", "eunuch", "heroin", "lynching", "marijuana", "meth",
    "methamphetamine", "narcotic", "nudist", "opium", "racism", "racist",
    "randy", "suicide", "terrorism", "terrorist",
}

# Anything whose definition mentions these is dropped, and a cleaner sense of the
# same word is used instead when WordNet has one. Word-boundary matched; the
# trailing forms are spelled out rather than stemmed so that "skill" is never
# mistaken for "kill" or "class" for a slur.
BLOCKED_IN_TEXT = [
    r"sex", r"sexes", r"sexual", r"sexually", r"sexuality", r"sexy", r"sexism",
    r"sexist", r"erotic", r"erotically", r"intercourse", r"coitus", r"copulation",
    r"copulate", r"copulating", r"fornication", r"orgasm", r"orgasms", r"libido",
    r"lust", r"lustful", r"lewd", r"obscene", r"obscenity", r"pornographic",
    r"pornography", r"porn", r"prostitute", r"prostitutes", r"prostitution",
    r"brothel", r"whore", r"harlot", r"rape", r"raped", r"rapist", r"incest",
    r"incestuous", r"pedophile", r"paedophile", r"molest", r"molesting",
    r"sodomy", r"masturbation", r"masturbate", r"ejaculation", r"semen",
    r"sperm", r"genital", r"genitals", r"genitalia", r"penis", r"phallus",
    r"vagina", r"vulva", r"clitoris", r"testicle", r"testicles", r"testis",
    r"scrotum", r"anus", r"rectum", r"buttock", r"buttocks", r"nipple",
    r"nipples", r"pubic", r"virginity", r"condom", r"contraceptive", r"abortion",
    r"menstrual", r"menstruation", r"homosexual", r"homosexuality",
    r"heterosexual", r"bisexual", r"lesbian", r"transgender", r"transsexual",
    r"transvestite", r"hermaphrodite", r"castration", r"castrate", r"eunuch",
    r"bestiality", r"nude", r"nudity", r"naked", r"nakedness", r"adultery",
    r"adulterous", r"promiscuous", r"promiscuity", r"concubine", r"venereal",
    r"syphilis", r"gonorrhea", r"gonorrhoea", r"racist", r"racism", r"racially",
    r"slur", r"slurs", r"cocaine", r"heroin", r"marijuana", r"cannabis",
    r"narcotic", r"narcotics", r"opium", r"methamphetamine", r"suicide",
    r"excrement", r"faeces", r"feces", r"defecate", r"defecation", r"urinate",
    r"urination", r"vulgar", r"profane", r"profanity", r"blasphemous",
]

_TEXT_RE = re.compile(r"\b(?:%s)\b" % "|".join(BLOCKED_IN_TEXT), re.IGNORECASE)


def blocked_word(word):
    """True if this headword must not appear in a built-in list."""
    return word.strip().lower() in BLOCKED_WORDS


def blocked_text(text):
    """True if this definition must not be shown."""
    return bool(_TEXT_RE.search(text or ""))


def first_match(text):
    """The term that caused blocked_text to fire, for reporting."""
    m = _TEXT_RE.search(text or "")
    return m.group(0) if m else None
