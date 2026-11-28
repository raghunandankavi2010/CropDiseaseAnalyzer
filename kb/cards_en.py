"""English treatment cards (the source of truth). Kannada and Hindi live in cards_kn.py / cards_hi.py.

Every chemical dose is copied from SOURCE (Govt. of India NIPHM, "AESA based IPM package: Tomato"),
which states it per acre. The "about N per litre" part is arithmetic on that figure, for knapsack users.
Leaf mold and target spot are not covered by the source, so their cards carry no chemical dose.
"""

SOURCE_TITLE = "NIPHM / Govt. of India: AESA based IPM package for Tomato"
SOURCE_URL = "https://niphm.gov.in/IPMPackages/Tomato.pdf"
CHECKED_ON = "2026-11-28"

SPRAY_SAFETY = [
    "Wear gloves, a mask and full sleeves while mixing and spraying.",
    "Spray in the cool morning or evening, never against the wind.",
    "Do not mix two products unless both labels allow it.",
    "Keep children and animals away; wash hands and clothes after spraying.",
]


def chem(product, dose, interval="", notes=""):
    return {"product": product, "dose": dose, "interval": interval, "notes": notes}


CARDS = {
    "tomato_early_blight": dict(
        title="Early blight",
        summary="A fungal disease (Alternaria) that starts on older, lower leaves and spreads up the plant in warm, wet weather.",
        symptoms=[
            "Small black spots on older leaves that grow into rings like a target (bull's eye).",
            "Yellowing around the spots; badly hit leaves dry and fall.",
            "Similar dark spots with rings on stems and on fruit near the stalk.",
        ],
        cultural=[
            "Remove and destroy the lowest spotted leaves.",
            "Pull out weeds and stray tomato plants around the field.",
            "Do not plant tomato next to an older tomato or potato crop.",
            "Next season, move the nursery to a new place and use a tolerant variety.",
        ],
        organic=[],
        chemical=[
            chem("Mancozeb 75% WG", "400 g in 200 l of water per acre (about 2 g per litre)", notes="Harvest at least 10 days after the last mancozeb spray."),
            chem("Azoxystrobin 23% SC", "200 ml in 200 l of water per acre (about 1 ml per litre)"),
            chem("Copper oxychloride 50% WP", "1000 g in 300-400 l of water per acre (about 2.5-3.3 g per litre)"),
        ],
        safety=SPRAY_SAFETY,
    ),
    "tomato_late_blight": dict(
        title="Late blight",
        summary="A fast-spreading disease (Phytophthora) in cool, wet or foggy weather. It can kill a field within days, so act quickly.",
        symptoms=[
            "Large dark, water-soaked patches on leaves, often starting at the edges.",
            "White fuzzy growth under the leaf in the early morning.",
            "Brown, greasy-looking patches on green fruit; stems turn dark.",
        ],
        cultural=[
            "Remove and destroy affected plants and fallen leaves; keep the field clean.",
            "Give light irrigation only; avoid wetting the leaves.",
            "Destroy nearby volunteer tomato and potato plants.",
        ],
        organic=[],
        chemical=[
            chem("Mancozeb 75% WP", "600-800 g in 300 l of water per acre (about 2-2.7 g per litre)", notes="Harvest at least 10 days after the last mancozeb spray."),
            chem("Cymoxanil 8% + mancozeb 64% WP", "600 g in 200-300 l of water per acre (about 2-3 g per litre)"),
            chem("Copper oxychloride 50% WP", "1000 g in 300-400 l of water per acre (about 2.5-3.3 g per litre)"),
        ],
        safety=SPRAY_SAFETY,
    ),
    "tomato_septoria_leaf_spot": dict(
        title="Septoria leaf spot",
        summary="A fungal leaf spot that starts on the lower leaves and moves upward, stripping the plant of leaves.",
        symptoms=[
            "Many small round spots with a grey centre and a dark edge.",
            "Spots begin on the lowest leaves and move up the plant.",
            "Spots join together and leaves dry and fall; fruit is rarely hit.",
        ],
        cultural=[
            "Remove and destroy the affected leaves and plant parts.",
            "Keep the plants well fed; weak plants are hit hardest.",
        ],
        organic=[],
        chemical=[
            chem("Mancozeb 75% WP", "600-800 g in 300 l of water per acre (about 2-2.7 g per litre)", notes="Harvest at least 10 days after the last mancozeb spray."),
        ],
        safety=SPRAY_SAFETY,
    ),
    "tomato_bacterial_spot": dict(
        title="Bacterial leaf spot",
        summary="A bacterial disease spread by rain splash and infected seed. Fungicides alone do not control it.",
        symptoms=[
            "Small brown, water-soaked round spots on leaves with a yellow ring around them.",
            "Older leaves can drop off.",
            "Raised, rough, scabby brown spots on green fruit.",
        ],
        cultural=[
            "Use seed and seedlings from healthy plants only.",
            "Remove stray tomato plants and old crop debris.",
            "Avoid overhead watering; do not work in the field when the plants are wet.",
        ],
        organic=[],
        chemical=[
            chem("Streptomycin sulphate 9% + tetracycline hydrochloride 1% SP (streptocycline)", "40-100 ppm (about 0.4-1 g in 10 litres of water)",
                 interval="Two sprays: one in the nursery, one after transplanting."),
        ],
        safety=SPRAY_SAFETY,
    ),
    "tomato_yellow_leaf_curl_virus": dict(
        title="Leaf curl virus",
        summary="A virus carried by whiteflies. Infected plants cannot be cured; protect healthy plants by controlling whiteflies.",
        symptoms=[
            "Leaves curl downward and crinkle; new leaves are yellowish.",
            "Old leaves turn thick, leathery and brittle.",
            "Plants are stunted and bushy and set little fruit.",
        ],
        cultural=[
            "Pull out and destroy infected plants early.",
            "Raise seedlings under insect net; never transplant sick seedlings.",
            "Grow maize or sorghum around the field as a barrier.",
            "Put up yellow sticky traps, 10 per acre, to catch whiteflies.",
            "Next season, use a leaf-curl-tolerant variety (ask your KVK).",
        ],
        organic=[
            "Spray neem seed kernel extract (NSKE) 5%.",
            "Or azadirachtin 5% neem extract: 80 g in 160 l of water per acre (about 0.5 g per litre).",
        ],
        chemical=[
            chem("Imidacloprid 17.8% SL", "60-70 ml in 200 l of water per acre (about 0.3-0.35 ml per litre)",
                 notes="Controls the whitefly, not the virus. Harvest at least 3 days after spraying."),
            chem("Thiamethoxam 25% WG", "80 g in 200 l of water per acre (about 0.4 g per litre)", notes="Controls the whitefly, not the virus."),
        ],
        safety=SPRAY_SAFETY,
    ),
    "tomato_mosaic_virus": dict(
        title="Mosaic virus",
        summary="A virus spread by infected seed, hands and tools. No spray cures it; prevention is the only control.",
        symptoms=[
            "Light and dark green patchy (mosaic) pattern on leaves.",
            "Leaves are small, puckered and twisted; sometimes thin like fern leaves.",
            "Plants are stunted, pale and spindly.",
        ],
        cultural=[
            "Pull out and destroy infected plants; wash hands and tools afterwards.",
            "Use seed from healthy plants only; never transplant sick seedlings.",
            "Do not smoke or chew tobacco while handling plants.",
            "Rotate with crops other than tobacco, potato, chilli, capsicum or brinjal.",
        ],
        organic=[],
        chemical=[],
        safety=["Do not spray chemicals for this disease: they do not work against the virus."],
    ),
    "tomato_spider_mites": dict(
        title="Red spider mite",
        summary="Tiny red mites under the leaves suck the sap in hot, dry weather. Look under the leaves with a hand lens.",
        symptoms=[
            "Fine yellow or white speckles on the upper side of leaves.",
            "Very fine webbing and tiny red dots under the leaves.",
            "Leaves turn bronze, dry and fall.",
        ],
        cultural=[
            "Remove and destroy badly affected plants.",
            "Grow tall border crops such as maize or sorghum.",
            "Protect natural enemies (predatory mites, ladybird beetles, lacewings): avoid unnecessary sprays.",
        ],
        organic=[],
        chemical=[
            chem("Fenazaquin 10% EC", "500 ml in 200 l of water per acre (about 2.5 ml per litre)", notes="Spray the underside of the leaves."),
        ],
        safety=SPRAY_SAFETY,
    ),
    "tomato_leaf_mold": dict(
        title="Leaf mould",
        summary="A fungal disease of humid, crowded crops and polyhouses. Improving air flow is the main control.",
        symptoms=[
            "Pale yellow patches on the upper side of older leaves.",
            "Olive-green to brown velvety growth under those patches.",
            "Leaves curl, dry and fall.",
        ],
        cultural=[
            "Remove and destroy affected leaves.",
            "Space and stake plants so air moves between them; prune the lower leaves.",
            "In a polyhouse, ventilate well and avoid wetting the leaves.",
        ],
        organic=[],
        chemical=[],
        safety=["The source used here gives no spray dose for leaf mould. Ask your Krishi Vigyan Kendra before spraying."],
    ),
    "tomato_target_spot": dict(
        title="Target spot",
        summary="A fungal disease (Corynespora) of warm, humid weather that causes ringed spots on leaves and fruit.",
        symptoms=[
            "Brown spots with light and dark rings on leaves.",
            "Spots join and leaves dry; sunken spots can appear on fruit.",
        ],
        cultural=[
            "Remove and destroy affected leaves and crop debris after harvest.",
            "Improve air flow: wider spacing, staking, pruning lower leaves.",
            "Avoid wetting the leaves when watering.",
        ],
        organic=[],
        chemical=[],
        safety=["The source used here gives no spray dose for target spot. Ask your Krishi Vigyan Kendra before spraying."],
    ),
    "tomato_healthy": dict(
        title="Healthy leaf",
        summary="No disease was found on this leaf. Keep checking the crop every few days, especially after rain.",
        symptoms=["Even green colour, no spots, curling or webbing."],
        cultural=[
            "Check the lower leaves and the underside of leaves once or twice a week.",
            "Remove weeds and stray tomato plants that can carry pests and disease.",
            "Water at the base of the plant, in the morning.",
        ],
        organic=[],
        chemical=[],
        safety=["No spray is needed for a healthy crop."],
    ),
}
