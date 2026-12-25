package com.invi.app.data.parser

import java.util.Locale

object EventCategoryClassifier {
    private val rules: List<Pair<EventCategory, List<String>>> = listOf(
        EventCategory.WEDDING to listOf(
            "wedding", "shaadi", "sangeet", "mehndi", "mehendi", "haldi", "baraat",
            "reception", "engagement", "nikah", "walima", "matrimony", "bride", "groom", "weds"
        ),
        EventCategory.BIRTHDAY_PARTY to listOf(
            "birthday", "bday", "b-day", "turns ", "turning ", "anniversary", "baby shower",
            "housewarming", "griha pravesh", "pool party", "afterparty", "after party", "farewell party"
        ),
        EventCategory.CONFERENCE_TECH to listOf(
            "tech fest", "techfest", "hackathon", "conference", "summit", "devfest", "symposium",
            "expo", "ai ", "cloud", "developer", "coding", "robotics", "blockchain", "startup", "demo day"
        ),
        EventCategory.WORKSHOP_SEMINAR to listOf(
            "workshop", "seminar", "webinar", "bootcamp", "boot camp", "masterclass",
            "training", "hands-on", "talk", "keynote", "panel discussion", "lecture"
        ),
        EventCategory.ACADEMIC to listOf(
            "convocation", "orientation", "annual day", "alumni", "college", "university",
            "campus", "graduation", "freshers", "farewell", "examination", "inauguration"
        ),
        EventCategory.CULTURAL_FESTIVAL to listOf(
            "cultural", "festival", "fest", "diwali", "navratri", "garba", "dandiya", "holi",
            "eid", "christmas", "ganesh", "durga puja", "carnival", "mela", "gala", "prom"
        ),
        EventCategory.CONCERT_MUSIC to listOf(
            "concert", "live music", "dj night", "show", "comedy", "stand-up", "standup",
            "theatre", "theater", "drama", "screening", "movie", "acoustic", "band", "performance"
        ),
        EventCategory.SPORTS to listOf(
            "tournament", "marathon", "run", "cricket", "football", "badminton", "chess",
            "match", "championship", "sports", "cycling", "yoga", "trek"
        ),
        EventCategory.RELIGIOUS to listOf(
            "pooja", "puja", "havan", "kirtan", "bhajan", "satsang", "prayer", "service",
            "mass", "baptism", "naming ceremony", "mundan", "katha", "temple", "church", "mosque"
        ),
        EventCategory.CORPORATE to listOf(
            "meetup", "networking", "townhall", "town hall", "launch", "investor",
            "board meeting", "annual general", "agm", "corporate", "business", "offsite"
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
}
