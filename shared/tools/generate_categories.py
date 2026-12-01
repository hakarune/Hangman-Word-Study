#!/usr/bin/env python3
"""Generate the themed word lists shipped in shared/wordlists/category_*.dat.

A plain hangman round gives the player the word's length and nothing else. Against
twenty-six letters that makes most rounds unwinnable, which is the wrong shape for an
app meant to help someone study. A category shown above the word is the traditional
fix and it costs nothing at play time.

The lists below are curated rather than derived: category membership is a fact about
meaning, and no amount of frequency banding recovers it. Each word is checked against
the bundled dictionary so nothing unspellable or misspelled ships, and words with
spaces are dropped because the gaps would give away the word boundary.

Outputs  shared/wordlists/category_<id>.dat, one word per line, lowercase, sorted

Usage:   python3 shared/tools/generate_categories.py [--check]
"""

import argparse
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(HERE))   # repo root
RAW = os.path.join(ROOT, "shared", "wordlists")

# Minimum words before a category is worth offering at all.
MIN_WORDS = 20

COUNTRY_NAMES = """
        afghanistan albania algeria andorra angola argentina armenia australia austria
        azerbaijan bahamas bahrain bangladesh barbados belarus belgium belize benin
        bhutan bolivia botswana brazil brunei bulgaria burundi cambodia cameroon canada
        chad chile china colombia comoros croatia cuba cyprus denmark djibouti dominica
        ecuador egypt eritrea estonia eswatini ethiopia fiji finland france gabon gambia
        georgia germany ghana greece grenada guatemala guinea guyana haiti honduras
        hungary iceland india indonesia iran iraq ireland israel italy jamaica japan
        jordan kazakhstan kenya kiribati kuwait kyrgyzstan laos latvia lebanon lesotho
        liberia libya liechtenstein lithuania luxembourg madagascar malawi malaysia
        maldives mali malta mauritania mauritius mexico micronesia moldova monaco
        mongolia montenegro morocco mozambique myanmar namibia nauru nepal netherlands
        nicaragua niger nigeria norway oman pakistan palau panama paraguay peru
        philippines poland portugal qatar romania russia rwanda samoa senegal serbia
        seychelles singapore slovakia slovenia somalia spain sudan suriname sweden
        switzerland syria taiwan tajikistan tanzania thailand togo tonga tunisia turkey
        turkmenistan tuvalu uganda ukraine uruguay uzbekistan vanuatu venezuela vietnam
        yemen zambia zimbabwe
""".split()

# Words allowed through even though the dictionary does not list them. It holds
# lowercase common words only, so proper nouns are absent - and a space category
# without planets in it is not much of a space category.
ALLOW_EXTRA = set(COUNTRY_NAMES) | {
    "jupiter", "mars", "mercury", "neptune", "pluto", "saturn", "uranus", "venus",
    "milky", "voyager", "blackhole", "cycling", "dodgeball", "olympic",
}

CATEGORIES = {
    "countries": """
        afghanistan albania algeria andorra angola argentina armenia australia austria
        azerbaijan bahamas bahrain bangladesh barbados belarus belgium belize benin
        bhutan bolivia botswana brazil brunei bulgaria burundi cambodia cameroon canada
        chad chile china colombia comoros croatia cuba cyprus denmark djibouti dominica
        ecuador egypt eritrea estonia eswatini ethiopia fiji finland france gabon gambia
        georgia germany ghana greece grenada guatemala guinea guyana haiti honduras
        hungary iceland india indonesia iran iraq ireland israel italy jamaica japan
        jordan kazakhstan kenya kiribati kuwait kyrgyzstan laos latvia lebanon lesotho
        liberia libya liechtenstein lithuania luxembourg madagascar malawi malaysia
        maldives mali malta mauritania mauritius mexico micronesia moldova monaco
        mongolia montenegro morocco mozambique myanmar namibia nauru nepal netherlands
        nicaragua niger nigeria norway oman pakistan palau panama paraguay peru
        philippines poland portugal qatar romania russia rwanda samoa senegal serbia
        seychelles singapore slovakia slovenia somalia spain sudan suriname sweden
        switzerland syria taiwan tajikistan tanzania thailand togo tonga tunisia turkey
        turkmenistan tuvalu uganda ukraine uruguay uzbekistan vanuatu venezuela vietnam
        yemen zambia zimbabwe
    """,
    "animals": """
        ant ape bat bear beaver bee beetle bird bison buffalo bug bull butterfly calf
        camel cat cattle chicken chimpanzee cobra colt cow coyote crab crane cricket
        crocodile crow cub deer dog dolphin donkey dove dragonfly duck eagle eel
        elephant elk falcon ferret finch fish flamingo fly fox frog gazelle gecko
        geese giraffe goat goldfish goose gopher gorilla grasshopper hamster hare
        hawk hedgehog hen heron hippopotamus horse hound hyena iguana insect jackal
        jaguar jellyfish kangaroo kitten koala ladybug lamb lemur leopard lion lizard
        llama lobster mammal mink mole mongoose monkey moose mosquito moth mouse mule
        newt octopus opossum ostrich otter owl ox oyster panda panther parrot peacock
        pelican penguin pheasant pig pigeon polecat pony porcupine possum puppy
        rabbit raccoon ram rat raven reindeer reptile rhinoceros robin rooster
        salamander salmon scorpion seagull seal shark sheep shrimp skunk sloth snail
        snake sparrow spider squid squirrel starfish stork swan tadpole tiger toad
        tortoise toucan trout tuna turkey turtle vulture walrus wasp weasel whale
        wolf wombat woodpecker worm yak zebra
    """,
    "food": """
        apple apricot artichoke asparagus avocado bacon bagel banana barley bean beef
        beet berry biscuit blackberry blueberry bread broccoli broth brownie butter
        cabbage cake candy cantaloupe caramel carrot cashew casserole cauliflower
        celery cereal cheese cherry chicken chili chocolate chowder cider cinnamon
        clam cocoa coconut coffee cookie corn crab cracker cranberry cream cucumber
        cupcake curry custard date dessert doughnut dumpling egg eggplant fig fish
        flour fruit garlic ginger grape grapefruit gravy ham hamburger honey jam
        jelly juice kale ketchup kiwi lamb lemon lentil lettuce lime lobster macaroni
        mango maple margarine marshmallow mayonnaise meat melon milk mint muffin
        mushroom mustard noodle nut oatmeal oil olive omelet onion orange oregano
        oyster pancake papaya parsley parsnip pasta pastry pea peach peanut pear
        pecan pepper pickle pie pineapple pizza plum popcorn pork potato pretzel
        pudding pumpkin radish raisin raspberry rhubarb rice roll salad salmon salsa
        salt sandwich sauce sausage seafood shrimp soup spaghetti spinach squash
        steak stew strawberry sugar syrup taco tangerine tea toast tomato tortilla
        tuna turkey turnip vanilla vegetable vinegar waffle walnut watermelon wheat
        yam yogurt zucchini
    """,
    "colors": """
        amber apricot aqua auburn azure beige black blue blush bronze brown burgundy
        charcoal cherry chestnut chocolate cobalt copper coral cream crimson cyan
        ebony emerald fuchsia gold golden gray green hazel indigo ivory jade khaki
        lavender lemon lilac lime magenta maroon mauve mint mustard navy ochre olive
        orange orchid peach pearl pewter pink plum purple red rose ruby russet rust
        saffron salmon sapphire scarlet sepia silver slate tan tangerine taupe teal
        topaz turquoise umber vermilion violet white yellow
    """,
    "body": """
        ankle arm artery back beard blood bone brain breath brow cheek chest chin
        collarbone ear elbow eye eyebrow eyelash face finger fingernail fist foot
        forehead freckle gum hair hand head heart heel hip jaw joint kidney knee
        knuckle leg limb lip liver lung mouth muscle nail neck nerve nose nostril
        palm pulse rib shin shoulder skin skull sole spine stomach thigh throat thumb
        toe tongue tooth vein waist wrist
    """,
    "school": """
        alphabet answer arithmetic art assignment atlas backpack bell binder book
        calculator calendar chalk chapter class classroom clock college compass
        composition computer crayon desk dictionary diploma drawing eraser essay exam
        folder geography glue grade gym handwriting history homework journal language
        learning lesson letter library lunch map marker math notebook number page
        paper pen pencil physics playground poem principal project question quiz read
        recess report ruler science scissors sentence spelling story student study
        subject teacher test textbook university vocabulary writing
    """,
    "nature": """
        acorn autumn bark bay beach blossom bough branch breeze brook bush canyon
        cave cliff cloud coast creek crystal dawn desert dew dirt drought dune dusk
        earth evening fern field flood flower fog forest fossil frost garden glacier
        granite grass grove hail hill horizon ice island jungle lake leaf lightning
        marsh meadow mist moon moss mountain mud nest ocean orchard pebble petal
        pine plain planet plant pond prairie rain rainbow reef ridge river rock root
        sand sapling sea season seed shade shore shrub sky snow soil spring star
        stone storm stream summer sun sunrise sunset swamp thunder tide tree tundra
        valley vine volcano water waterfall wave weather weed wildflower wind winter
        wood
    """,
    "clothing": """
        apron bandana belt blazer blouse boot bracelet buckle button cap cape cardigan
        coat collar costume cotton denim dress earring fabric glove gown hat helmet
        hood jacket jeans jersey kimono lace leather mitten necklace overall pajamas
        pants parka pocket poncho purse raincoat ribbon ring robe sandal sash scarf
        shawl shirt shoe shorts silk skirt slacks sleeve slipper sneaker sock
        stocking suit sweater sweatshirt tie trousers tunic turtleneck uniform veil
        vest wool zipper
    """,
    "jobs": """
        accountant actor architect artist astronaut athlete author baker banker
        barber biologist builder butcher captain carpenter cashier chef chemist
        clerk coach composer conductor cook dancer dentist designer detective doctor
        driver editor electrician engineer explorer farmer firefighter fisherman
        florist gardener geologist guard guide historian inventor janitor jeweler
        journalist judge lawyer librarian lifeguard locksmith mechanic merchant
        miner musician nurse optician painter paramedic pharmacist philosopher
        photographer physician pilot plumber poet police professor programmer ranger
        reporter sailor scientist sculptor secretary senator sheriff singer soldier
        surgeon tailor teacher technician therapist translator tutor typist
        veterinarian waiter welder writer zookeeper
    """,
    "transport": """
        aircraft airplane ambulance anchor automobile balloon barge bicycle boat
        bridge bus cab cabin canoe car caravan cargo carriage cart compass convoy
        crane cruiser cycle dinghy dock engine ferry fleet freight gondola harbor
        helicopter highway jeep jet kayak lane launch limousine locomotive motor
        motorcycle oar parachute passenger path pilot port propeller raft rail
        railroad road rocket rudder sail sailboat scooter ship shuttle sled sleigh
        steamer street subway tanker taxi tire track tractor traffic trailer train
        tram transit truck tugboat tunnel van vehicle vessel voyage wagon wheel yacht
    """,
    "sports": """
        archery arena athlete badminton ball base baseball basket basketball bat
        bicycle bowling boxing canoe captain catcher champion cleat climbing coach
        court cricket cycling dart defense discus dive diving dodgeball dribble
        fencing field football fumble game goal goalie golf gym gymnast gymnastics
        helmet hiking hockey hurdle inning jersey judo jump karate kayak kick lacrosse
        league marathon match medal net offense olympic paddle pitcher player polo
        puck racket referee relay rink rowing rugby runner running sailing score
        scuba serve skate skateboard skating ski skiing sled snowboard soccer
        softball sprint stadium surfing swimmer swimming team tennis throw track
        trophy umpire volleyball wrestling yoga
    """,
    "space": """
        alien asteroid astronaut astronomy atmosphere aurora axis beam binary
        blackhole celestial cluster comet constellation corona cosmic cosmos crater
        crescent dust earth eclipse equinox galaxy gravity helium horizon hydrogen
        interstellar jupiter launch light lunar mars mercury meteor meteorite milky
        module moon nebula neptune nova observatory orbit oxygen planet pluto probe
        pulsar quasar radiation ray rocket satellite saturn shuttle sky solar
        spacecraft spaceship sphere star stardust stellar sun sunspot supernova
        telescope terrain universe uranus vacuum venus void voyager
    """,
    "house": """
        attic balcony basement bathroom bathtub bed bedroom bench blanket bookcase
        bowl broom brush bucket cabinet candle carpet ceiling cellar chair chimney
        closet couch counter cradle cupboard curtain cushion desk dish door doorbell
        doorway drawer dresser driveway fence fireplace floor fork furnace furniture
        garage garden gate glass hall hallway hammer hanger heater hinge hose house
        kettle key kitchen knife ladder lamp lantern laundry lawn library lock
        mailbox mantel mattress mirror mop napkin oven painting pantry patio
        pillow plate porch quilt radiator refrigerator roof rug shelf shower sink
        sofa stairs stool stove table towel vase wall wardrobe window yard
    """,
}


def load_dictionary():
    with open(os.path.join(RAW, "wordlist.dat"), encoding="utf-8") as fh:
        return {w for w in (line.strip().lower() for line in fh) if w}


def build():
    known = load_dictionary()
    out, report = {}, []
    for name, blob in sorted(CATEGORIES.items()):
        words = sorted({w.strip().lower() for w in blob.split() if w.strip()})
        # A word that is not in the shipped dictionary is either a typo here or a
        # spelling the game would never otherwise show. Drop it and say so.
        missing = [w for w in words if w not in known and w not in ALLOW_EXTRA]
        kept = [w for w in words
                if (w in known or w in ALLOW_EXTRA) and " " not in w and len(w) >= 3]
        assert len(kept) >= MIN_WORDS, f"{name} has only {len(kept)} usable words"
        assert len(kept) == len(set(kept)), f"{name} has duplicates"
        out[name] = kept
        report.append((name, len(kept), len(missing), missing[:6]))
    return out, report


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--check", action="store_true",
                    help="verify the committed files match; write nothing")
    args = ap.parse_args()

    lists, report = build()
    stale = False
    for name, words in sorted(lists.items()):
        path = os.path.join(RAW, f"category_{name}.dat")
        body = "\n".join(words) + "\n"
        if args.check:
            current = open(path, encoding="utf-8").read() if os.path.exists(path) else None
            if current != body:
                print(f"STALE: {os.path.basename(path)}", file=sys.stderr)
                stale = True
        else:
            with open(path, "w", encoding="utf-8") as fh:
                fh.write(body)

    for name, kept, dropped, examples in report:
        note = f"  (dropped {dropped}: {', '.join(examples)})" if dropped else ""
        print(f"  {name:11} {kept:4} words{note}")

    if args.check and stale:
        print("\nCommitted category lists are out of date.", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
