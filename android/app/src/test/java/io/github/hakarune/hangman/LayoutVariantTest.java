// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 hakarune
package io.github.hakarune.hangman;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Every configuration variant of a layout must declare the same view ids.
 *
 * <p>This is not a style rule. The activities wire their views by id in
 * {@code onCreate} and dereference the result immediately, so a view present in
 * {@code layout/} and missing from {@code layout-land/} is a {@code NullPointerException}
 * on rotation - and on Android TV, which is landscape-only, on launch. Nothing else
 * catches it: {@code R.id.speak} resolves at compile time as long as a single layout
 * declares it, and lint sees two valid files.
 *
 * <p>That exact bug shipped: the speak button was added to the portrait layout only,
 * and the app died on every TV launch.
 */
public class LayoutVariantTest {

    private static final Pattern ID = Pattern.compile("@\\+id/(\\w+)");
    private static final Pattern INCLUDE = Pattern.compile("layout=\"@layout/(\\w+)\"");

    /** The res directory, whether tests run from the module or the repository root. */
    private static File res() {
        for (String path : new String[]{"src/main/res", "android/app/src/main/res"}) {
            File f = new File(path);
            if (f.isDirectory()) {
                return f;
            }
        }
        throw new IllegalStateException("cannot locate res/ from " + new File(".").getAbsolutePath());
    }

    /** Ids declared by a layout, including those of any layout it includes. */
    private static Set<String> ids(File res, File layout) throws IOException {
        Set<String> out = new TreeSet<>();
        String text = new String(Files.readAllBytes(layout.toPath()), StandardCharsets.UTF_8);
        Matcher m = ID.matcher(text);
        while (m.find()) {
            out.add(m.group(1));
        }
        Matcher inc = INCLUDE.matcher(text);
        while (inc.find()) {
            File included = new File(res, "layout/" + inc.group(1) + ".xml");
            if (included.isFile()) {
                out.addAll(ids(res, included));
            }
        }
        return out;
    }

    private static List<File> variantDirs(File res) {
        List<File> out = new ArrayList<>();
        File[] all = res.listFiles();
        if (all != null) {
            for (File d : all) {
                if (d.isDirectory() && d.getName().startsWith("layout-")) {
                    out.add(d);
                }
            }
        }
        return out;
    }

    @Test
    public void everyLayoutVariantDeclaresTheSameIds() throws IOException {
        File res = res();
        File base = new File(res, "layout");
        int compared = 0;
        for (File variantDir : variantDirs(res)) {
            File[] variants = variantDir.listFiles();
            if (variants == null) {
                continue;
            }
            for (File variant : variants) {
                File original = new File(base, variant.getName());
                if (!original.isFile()) {
                    continue;
                }
                assertEquals(
                        variantDir.getName() + "/" + variant.getName()
                                + " declares different ids than layout/" + variant.getName()
                                + " - an activity wiring these by id will crash on"
                                + " whichever variant is missing one",
                        ids(res, original), ids(res, variant));
                compared++;
            }
        }
        assertTrue("found no layout variants to compare; has res/layout-land gone?",
                compared > 0);
    }
}
