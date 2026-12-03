package com.sabil.qnow.domain.ai

/** A look a customer can preview on their own photo. [prompt] is what the AI is asked to do. */
data class StyleOption(val id: String, val name: String, val note: String, val prompt: String)

data class StyleGroup(val id: String, val title: String, val options: List<StyleOption>)

/**
 * A haircut. [detail] says exactly what a barber would cut (lengths, where a fade starts, how the
 * top is styled), so the picture really looks like the name. A short name alone ("quiff") left
 * the AI guessing, and the result often didn't match.
 */
private fun cut(id: String, name: String, note: String, detail: String) =
    StyleOption(
        id, name, note,
        "Restyle only the hair on the head into a $name. It must clearly look like a classic $name as a professional " +
            "barber or stylist would cut it: $detail. The hairline stays natural. Make the change obvious, not subtle.",
    )

private fun colour(id: String, name: String, note: String, detail: String) =
    StyleOption(id, name, note, "Change only the hair colour to $detail, evenly from roots to ends unless said otherwise. Keep the current haircut shape and length exactly.")

/**
 * The style catalogue. Names are the standard ones used by professional barbers and salons
 * (the same names Indian chains and international stylists put on their menus), and each one is
 * described in measurable terms. Haircuts and colours are separate so a customer can combine them
 * (e.g. "Low fade" + "Ash grey"). The AI keeps the face as is.
 */
object HairStyles {
    val men = StyleGroup("men", "Men", listOf(
        cut("buzz", "Buzz cut", "Very short all over",
            "clipped the same very short length all over the head, about 3 mm, scalp faintly visible, no fringe, no styling"),
        cut("crew", "Crew cut", "Short sides, a little length on top",
            "sides and back clipped short (about 6 mm) and tapered, top about 2–3 cm and slightly longer at the front, lightly brushed up"),
        cut("low_fade", "Low fade", "Fade starting low above the ears",
            "a skin fade that starts just above the ears and the neckline (bare skin at the very bottom) and blends upward; top kept 4–5 cm, textured"),
        cut("mid_fade", "Mid fade", "Fade from the temples",
            "a skin fade that starts at temple height, halfway up the sides, blending smoothly into a 4–5 cm textured top"),
        cut("high_fade", "High fade", "Sharp, bold fade",
            "a skin fade that goes high up the sides to the top corners of the head, strong contrast with a short 2–3 cm top"),
        cut("taper", "Taper", "Gradual, natural taper",
            "hair gets shorter only at the sideburns and the back of the neck, the rest of the sides keep some length (no bare skin); natural 5 cm top"),
        cut("undercut", "Undercut", "Short sides, long top",
            "sides and back shaved very short in one length, with a sharp disconnected line to a long 10–12 cm top that is swept back"),
        cut("pompadour", "Pompadour", "Volume swept up and back",
            "long 10 cm top blow-dried with big height at the front and combed up and back, glossy; short tapered sides"),
        cut("quiff", "Quiff", "Front styled up",
            "the front 6–8 cm combed upward and slightly back into a rounded lift, the rest of the top shorter, sides short and faded"),
        cut("side_part", "Side part", "Smart classic parting",
            "a clear straight parting line on one side, the top 6 cm combed neatly across to the other side, short tidy tapered sides"),
        cut("slick_back", "Slick back", "Combed straight back",
            "top hair 8–10 cm combed straight back from the forehead with a wet-look shine, no parting, sides combed back too"),
        cut("french_crop", "French crop", "Short fringe, faded sides",
            "a short textured top pushed forward into a short straight fringe across the forehead (about 1–2 cm above the eyebrows), sides faded"),
        cut("caesar", "Caesar cut", "Short, even forward fringe",
            "short hair (2–3 cm) all combed forward on top ending in a short, straight horizontal fringe across the forehead, short sides"),
        cut("ivy", "Ivy League", "Longer crew cut",
            "a crew cut left long enough on top (4–5 cm) to have a neat side parting, short tapered sides, clean and preppy"),
        cut("faux_hawk", "Faux hawk", "Centre strip styled up",
            "the centre strip of hair on top styled up into a pointed ridge from front to back, sides short but not shaved"),
        cut("mohawk", "Mohawk", "Bold centre strip",
            "both sides of the head shaved to bare skin, leaving a tall narrow strip of hair down the middle from forehead to neck, standing up"),
        cut("textured_fringe", "Textured crop", "Messy forward fringe",
            "a choppy, piece-y top pushed forward into a messy fringe, with a low fade on the sides"),
        cut("curly_top", "Curly top", "Curls on top, short sides",
            "defined springy curls 5–7 cm on top, with the back and sides faded short"),
        cut("modern_mullet", "Modern mullet", "Short front, longer back",
            "short textured front and sides, with the hair at the back of the neck left noticeably longer (about 8–10 cm)"),
        cut("spiky", "Spiky", "Short spikes",
            "short hair 3–4 cm on top styled with gel into many small upright spikes, short sides"),
        cut("long_layers_m", "Long layered", "Shoulder length",
            "hair grown to the shoulders with soft layers, worn loose and natural"),
        cut("man_bun", "Man bun", "Long hair tied up",
            "long hair pulled back and tied into a neat round bun at the back of the crown"),
        cut("afro", "Afro", "Full natural volume",
            "tightly coiled hair grown out into a full, evenly rounded afro shape"),
        cut("cornrows", "Cornrows", "Neat braided rows",
            "hair braided flat to the scalp in straight parallel rows running from the forehead to the back"),
        cut("dreadlocks", "Dreadlocks", "Medium locs",
            "hair formed into many rope-like dreadlocks reaching the chin"),
    ))

    val women = StyleGroup("women", "Women", listOf(
        cut("pixie", "Pixie cut", "Short and chic",
            "very short cropped hair, 2–5 cm, short at the sides and back, a little longer and soft on top with a light side fringe"),
        cut("bixie", "Bixie", "Between a bob and a pixie",
            "a cross between a bob and a pixie: ear-length, shaggy soft layers, short at the back"),
        cut("bob", "Classic bob", "Chin length",
            "straight hair cut to one length at the chin, even all round, a clean blunt line"),
        cut("lob", "Lob", "Long bob to the shoulders",
            "a long bob ending just above the shoulders, straight or softly waved, one length"),
        cut("asym_bob", "Asymmetric bob", "One side longer",
            "a bob that is clearly longer on one side (reaching the jaw) and shorter on the other side"),
        cut("curly_bob", "Curly bob", "Short with curls",
            "a chin-length bob with springy defined curls and volume"),
        cut("long_layers", "Long layers", "Soft movement",
            "long hair past the shoulders with soft layers and face-framing pieces at the front"),
        cut("butterfly", "Butterfly cut", "Bouncy layers",
            "long hair with short layers around the face at cheekbone level and longer layers behind, blow-dried with lots of bounce"),
        cut("shag", "Shag", "Choppy layers",
            "a shoulder-length choppy layered cut with lots of texture and a wispy fringe"),
        cut("wolf", "Wolf cut", "Shag meets mullet",
            "heavy choppy layers with big volume at the crown, shorter on top and longer at the back like a mullet, with a fringe"),
        cut("curtain_bangs", "Curtain bangs", "Parted fringe",
            "long hair with a fringe parted in the middle that sweeps to both sides like opened curtains, framing the face"),
        cut("blunt_bangs", "Blunt bangs", "Straight full fringe",
            "long straight hair with a thick, straight-cut full fringe at eyebrow level"),
        cut("feathered", "Feathered", "Soft flicked layers",
            "layered hair with the front pieces blow-dried and flicked back away from the face"),
        cut("beach_waves", "Beach waves", "Loose waves",
            "long hair in loose, relaxed, tousled waves from the middle to the ends"),
        cut("sleek_straight", "Sleek straight", "Glossy and straight",
            "long hair ironed completely straight, smooth and glossy, middle parting"),
        cut("high_pony", "High ponytail", "Pulled up high",
            "all the hair pulled back smoothly and tied in a ponytail high on the crown"),
        cut("bun", "Top bun", "Neat bun",
            "all the hair pulled up and wrapped into a neat round bun on top of the head"),
        cut("braid_crown", "Braided crown", "Braid around the head",
            "the hair braided and wrapped all around the head like a crown"),
        cut("french_braid", "French braid", "Single classic braid",
            "one tight French braid starting at the top of the head and running down the back"),
    ))

    val kids = StyleGroup("kids", "Kids", listOf(
        cut("kids_crew", "Kids crew", "Easy and neat", "a short neat child's crew cut: short sides, 2 cm on top brushed forward"),
        cut("kids_fade", "Kids fade", "Trendy fade", "a child's low fade on the sides with a short textured top"),
        cut("kids_undercut", "Kids undercut", "Longer top", "a child's undercut: very short sides and a longer top combed to the side"),
        cut("bowl", "Bowl cut", "Rounded fringe", "a rounded bowl cut, one length all around with a straight fringe"),
        cut("kids_bob", "Little bob", "Short bob", "a short chin-length child's bob with a fringe"),
        cut("pigtails", "Pigtails", "Two bunches", "the hair parted in the middle and tied into two neat pigtails"),
        cut("kids_braids", "Braids", "Two plaits", "the hair parted in the middle and braided into two neat plaits"),
    ))

    val beard = StyleGroup("beard", "Beard", listOf(
        StyleOption("clean", "Clean shave", "No facial hair", "Remove all facial hair for a smooth clean shave. Do not change the hair on the head."),
        StyleOption("stubble", "Stubble", "Light stubble", "Give the person an even 2–3 mm stubble on the cheeks, jaw, chin and upper lip. Do not change the hair on the head."),
        StyleOption("short_boxed", "Short boxed beard", "Neat and trimmed", "Give the person a short boxed beard about 1 cm long with sharp clean cheek lines and a neat neckline, joined to a moustache. Do not change the hair on the head."),
        StyleOption("full_beard", "Full beard", "Thick and groomed", "Give the person a thick full beard about 3–4 cm long covering cheeks, jaw and chin, well groomed, with a full moustache. Do not change the hair on the head."),
        StyleOption("goatee", "Goatee", "Chin beard", "Give the person a goatee: hair only on the chin, cheeks shaved clean, no moustache. Do not change the hair on the head."),
        StyleOption("van_dyke", "Van Dyke", "Goatee + moustache", "Give the person a Van Dyke: a pointed chin beard plus a separate moustache that does not connect to it, cheeks shaved. Do not change the hair on the head."),
        StyleOption("handlebar", "Handlebar moustache", "Curled moustache", "Give the person a long moustache with the ends curled upward like a handlebar, the rest of the face shaved. Do not change the hair on the head."),
    ))

    val colours = StyleGroup("colour", "Colour & dye", listOf(
        colour("black", "Natural black", "Deep black", "a natural deep black"),
        colour("dark_brown", "Dark brown", "Rich brown", "a rich dark brown"),
        colour("chestnut", "Chestnut", "Warm brown", "a warm chestnut brown"),
        colour("burgundy", "Burgundy", "Wine red", "a deep burgundy wine red"),
        colour("copper", "Copper red", "Bright copper", "a bright copper red"),
        colour("henna", "Henna", "Natural henna red", "a natural henna orange-red tint"),
        colour("honey", "Honey blonde", "Warm blonde", "a warm honey blonde"),
        colour("platinum", "Platinum blonde", "Icy blonde", "an icy platinum blonde"),
        colour("ash_grey", "Ash grey", "Cool grey", "a cool ash grey"),
        colour("silver", "Silver", "Bright silver", "a bright metallic silver"),
        colour("highlights", "Highlights", "Light streaks", "the current base colour with thin soft caramel highlight streaks through the top and front"),
        colour("balayage", "Balayage", "Hand-painted fade", "a caramel balayage: natural dark at the roots, blending to light caramel through the lengths and ends"),
        colour("ombre", "Ombre", "Dark to light", "an ombre: dark roots for the top third, fading clearly to light blonde ends"),
        colour("pastel_pink", "Pastel pink", "Soft pink", "a soft pastel pink"),
        colour("blue", "Electric blue", "Bold blue", "a bold electric blue"),
        colour("purple", "Violet", "Rich purple", "a rich violet purple"),
    ))

    val groups = listOf(men, women, kids, beard, colours)

    /** Instruction for any mix of a haircut, a beard and a colour picked together. */
    fun promptFor(picks: List<StyleOption>): String = buildString {
        append("Edit this photo of a real person to preview a new look at a salon. ")
        picks.forEach { append(it.prompt).append(' ') }
        append("Keep the person's face, identity, expression, skin tone, age, clothing, pose, lighting and background exactly the same. ")
        append("Make it photorealistic, like a real photo taken after the visit. Return one edited image.")
    }

    /** The instruction sent with the customer's photo. Identity-preserving and realistic. */
    fun prompt(cut: StyleOption?, colour: StyleOption?): String = buildString {
        append("Edit this photo of a real person to preview a new look at a salon. ")
        cut?.let { append(it.prompt).append(' ') }
        colour?.let { append(it.prompt).append(' ') }
        append("Keep the person's face, identity, expression, skin tone, age, clothing, pose, lighting and background exactly the same. ")
        append("Make it photorealistic, like a real photo taken after the visit. Return one edited image.")
    }
}
