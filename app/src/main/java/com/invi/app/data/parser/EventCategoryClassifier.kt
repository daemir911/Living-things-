package com.invi.app.data.parser

import java.util.Locale

object EventCategoryClassifier {
    private val rules: List<Pair<EventCategory, List<String>>> = listOf(
        EventCategory.WEDDING to listOf(
            "wedding", "shaadi", "sangeet", "mehndi", "mehendi", "haldi", "baraat", "vidai",
            "reception", "engagement", "roka", "tilak", "shagun", "nikah", "walima",
            "matrimony", "bride", "groom", "weds", "savethedate", "save the date"
        ),
        EventCategory.BIRTHDAY_PARTY to listOf(
            "birthday", "bday", "b-day", "turns ", "turning ", "anniversary", "baby shower",
            "seemanth", "housewarming", "griha pravesh", "vastu", "pool party", "afterparty",
            "after party", "farewell party", "cocktail", "brunch", "dinner party", "get together"
        ),
        EventCategory.CONFERENCE_TECH to listOf(
            "tech fest", "techfest", "hackathon", "ideathon", "datathon", "webathon",
            "conference", "summit", "devfest", "symposium", "expo", "ai ", "cloud",
            "developer", "coding", "codebreakers", "code ", "fizzbuzz", "ctf", "bug hunt",
            "programming", "robotics", "blockchain", "startup", "demo day", "esports", "gaming",
            "quiz", "contest", "competition", "edition"
        ),
        EventCategory.WORKSHOP_SEMINAR to listOf(
            "workshop", "seminar", "webinar", "bootcamp", "boot camp", "masterclass",
            "training", "hands-on", "talk", "keynote", "panel discussion", "lecture",
            "mun", "debate", "session"
        ),
        EventCategory.ACADEMIC to listOf(
            "convocation", "orientation", "annual day", "alumni", "college", "university",
            "campus", "graduation", "freshers", "farewell", "examination", "inauguration",
            "open house", "exhibition", "science fair"
        ),
        EventCategory.CULTURAL_FESTIVAL to listOf(
            "cultural", "festival", "fest", "diwali", "navratri", "garba", "dandiya", "holi",
            "eid", "christmas", "ganesh", "durga puja", "carnival", "mela", "gala", "prom",
            "flea", "pop-up", "popup", "bazaar"
        ),
        EventCategory.CONCERT_MUSIC to listOf(
            "concert", "live music", "dj night", "show", "comedy", "stand-up", "standup",
            "theatre", "theater", "drama", "screening", "movie", "acoustic", "band", "performance",
            "open mic", "karaoke", "gig"
        ),
        EventCategory.SPORTS to listOf(
            "tournament", "marathon", "run", "cricket", "football", "badminton", "chess",
            "match", "championship", "sports", "cycling", "yoga", "trek", "fitness", "kabaddi"
        ),
        EventCategory.RELIGIOUS to listOf(
            "pooja", "puja", "havan", "kirtan", "bhajan", "satsang", "prayer", "service",
            "mass", "baptism", "naming ceremony", "namkaran", "mundan", "katha", "temple",
            "church", "mosque", "satyanarayan", "bhumi pujan", "jagran", "mata ki chowki", "upnayanam"
        ),
        EventCategory.CORPORATE to listOf(
            "meetup", "networking", "townhall", "town hall", "launch", "investor",
            "board meeting", "annual general", "agm", "corporate", "business", "offsite",
            "trade show", "product reveal"
        )
    )

    fun classify(fullText: String, eventName: String = ""): EventCategory {
        val hay = "$eventName $eventName $fullText".lowercase(Locale.ENGLISH)
        var bestCategory = EventCategory.GENERAL
        var bestScore = 0
        for ((category, keywords) in rules) {
            val score = keywords.count { kw -> hay.contains(kw) }
            if (score > bestScore) {
                bestScore = score
                bestCategory = category
            }
        }
        return bestCategory
    }

    /**
     * Produces a crisp human-readable description of what the scanned card/poster is about.
     */
    fun describeEventType(category: EventCategory, fullText: String, eventName: String = ""): String {
        val hay = "$eventName $fullText".lowercase(Locale.ENGLISH)
        return when {
            hay.contains("hackathon") -> "Hackathon"
            hay.contains("fizzbuzz") || hay.contains("coding") || hay.contains("codebreakers") || hay.contains("ctf") ->
                "Coding competition"
            hay.contains("tech fest") || hay.contains("techfest") -> "Tech festival"
            hay.contains("wedding") || hay.contains("shaadi") -> "Wedding celebration"
            hay.contains("reception") -> "Wedding reception"
            hay.contains("sangeet") -> "Sangeet night"
            hay.contains("haldi") -> "Haldi ceremony"
            hay.contains("mehndi") || hay.contains("mehendi") -> "Mehndi ceremony"
            hay.contains("engagement") || hay.contains("roka") -> "Engagement ceremony"
            hay.contains("birthday") || hay.contains("bday") -> "Birthday celebration"
            hay.contains("anniversary") -> "Anniversary celebration"
            hay.contains("baby shower") -> "Baby shower"
            hay.contains("housewarming") || hay.contains("griha pravesh") -> "Housewarming ceremony"
            hay.contains("workshop") || hay.contains("bootcamp") -> "Hands-on workshop"
            hay.contains("webinar") -> "Online webinar"
            hay.contains("seminar") || hay.contains("keynote") -> "Seminar / talk"
            hay.contains("conference") || hay.contains("summit") -> "Conference / summit"
            hay.contains("convocation") -> "Convocation ceremony"
            hay.contains("alumni") -> "Alumni meetup"
            hay.contains("stand-up") || hay.contains("standup") || hay.contains("comedy") -> "Stand-up comedy show"
            hay.contains("concert") || hay.contains("live music") || hay.contains("dj night") -> "Live music event"
            hay.contains("exhibition") || hay.contains("expo") -> "Exhibition / expo"
            hay.contains("marathon") -> "Marathon / run"
            hay.contains("tournament") || hay.contains("championship") -> "Sports tournament"
            hay.contains("pooja") || hay.contains("puja") || hay.contains("satyanarayan") -> "Religious pooja ceremony"
            else -> category.displayName
        }
    }
}
