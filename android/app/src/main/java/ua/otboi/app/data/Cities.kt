package ua.otboi.app.data

import ua.otboi.app.i18n.T
import java.time.ZoneId
import java.time.ZonedDateTime

/** Город для мировых часов: часовой пояс, страна (для флага) и название на трёх языках. */
data class City(val id: String, val zone: String, val country: String, val en: String, val uk: String, val ru: String) {
    val name: String
        get() = when (T.code) {
            "uk" -> uk
            "ru" -> ru
            else -> en
        }

    /** Флаг страны из букв кода (🇺🇦 и т. п.). */
    val flag: String
        get() = country.uppercase().map { String(Character.toChars(0x1F1E6 + (it - 'A'))) }.joinToString("")

    /** Часовой пояс; если на старом телефоне его нет — UTC. */
    val zoneId: ZoneId get() = runCatching { ZoneId.of(zone) }.getOrDefault(ZoneId.of("UTC"))

    fun matches(q: String): Boolean {
        val s = q.trim().lowercase()
        if (s.isEmpty()) return true
        return listOf(en, uk, ru, id).any { it.lowercase().contains(s) }
    }
}

object Cities {
    val all = listOf(
        City("kyiv", "Europe/Kiev", "UA", "Kyiv", "Київ", "Киев"),
        City("london", "Europe/London", "GB", "London", "Лондон", "Лондон"),
        City("dublin", "Europe/Dublin", "IE", "Dublin", "Дублін", "Дублин"),
        City("lisbon", "Europe/Lisbon", "PT", "Lisbon", "Лісабон", "Лиссабон"),
        City("reykjavik", "Atlantic/Reykjavik", "IS", "Reykjavik", "Рейк'явік", "Рейкьявик"),
        City("paris", "Europe/Paris", "FR", "Paris", "Париж", "Париж"),
        City("berlin", "Europe/Berlin", "DE", "Berlin", "Берлін", "Берлин"),
        City("munich", "Europe/Berlin", "DE", "Munich", "Мюнхен", "Мюнхен"),
        City("warsaw", "Europe/Warsaw", "PL", "Warsaw", "Варшава", "Варшава"),
        City("krakow", "Europe/Warsaw", "PL", "Kraków", "Краків", "Краков"),
        City("wroclaw", "Europe/Warsaw", "PL", "Wrocław", "Вроцлав", "Вроцлав"),
        City("prague", "Europe/Prague", "CZ", "Prague", "Прага", "Прага"),
        City("vienna", "Europe/Vienna", "AT", "Vienna", "Відень", "Вена"),
        City("bratislava", "Europe/Bratislava", "SK", "Bratislava", "Братислава", "Братислава"),
        City("budapest", "Europe/Budapest", "HU", "Budapest", "Будапешт", "Будапешт"),
        City("rome", "Europe/Rome", "IT", "Rome", "Рим", "Рим"),
        City("milan", "Europe/Rome", "IT", "Milan", "Мілан", "Милан"),
        City("madrid", "Europe/Madrid", "ES", "Madrid", "Мадрид", "Мадрид"),
        City("barcelona", "Europe/Madrid", "ES", "Barcelona", "Барселона", "Барселона"),
        City("amsterdam", "Europe/Amsterdam", "NL", "Amsterdam", "Амстердам", "Амстердам"),
        City("brussels", "Europe/Brussels", "BE", "Brussels", "Брюссель", "Брюссель"),
        City("zurich", "Europe/Zurich", "CH", "Zurich", "Цюрих", "Цюрих"),
        City("copenhagen", "Europe/Copenhagen", "DK", "Copenhagen", "Копенгаген", "Копенгаген"),
        City("stockholm", "Europe/Stockholm", "SE", "Stockholm", "Стокгольм", "Стокгольм"),
        City("oslo", "Europe/Oslo", "NO", "Oslo", "Осло", "Осло"),
        City("helsinki", "Europe/Helsinki", "FI", "Helsinki", "Гельсінкі", "Хельсинки"),
        City("tallinn", "Europe/Tallinn", "EE", "Tallinn", "Таллінн", "Таллин"),
        City("riga", "Europe/Riga", "LV", "Riga", "Рига", "Рига"),
        City("vilnius", "Europe/Vilnius", "LT", "Vilnius", "Вільнюс", "Вильнюс"),
        City("chisinau", "Europe/Chisinau", "MD", "Chișinău", "Кишинів", "Кишинёв"),
        City("bucharest", "Europe/Bucharest", "RO", "Bucharest", "Бухарест", "Бухарест"),
        City("sofia", "Europe/Sofia", "BG", "Sofia", "Софія", "София"),
        City("athens", "Europe/Athens", "GR", "Athens", "Афіни", "Афины"),
        City("istanbul", "Europe/Istanbul", "TR", "Istanbul", "Стамбул", "Стамбул"),
        City("tbilisi", "Asia/Tbilisi", "GE", "Tbilisi", "Тбілісі", "Тбилиси"),
        City("yerevan", "Asia/Yerevan", "AM", "Yerevan", "Єреван", "Ереван"),
        City("baku", "Asia/Baku", "AZ", "Baku", "Баку", "Баку"),
        City("telaviv", "Asia/Jerusalem", "IL", "Tel Aviv", "Тель-Авів", "Тель-Авив"),
        City("cairo", "Africa/Cairo", "EG", "Cairo", "Каїр", "Каир"),
        City("dubai", "Asia/Dubai", "AE", "Dubai", "Дубай", "Дубай"),
        City("astana", "Asia/Almaty", "KZ", "Astana", "Астана", "Астана"),
        City("tashkent", "Asia/Tashkent", "UZ", "Tashkent", "Ташкент", "Ташкент"),
        City("delhi", "Asia/Kolkata", "IN", "Delhi", "Делі", "Дели"),
        City("bangkok", "Asia/Bangkok", "TH", "Bangkok", "Бангкок", "Бангкок"),
        City("singapore", "Asia/Singapore", "SG", "Singapore", "Сінгапур", "Сингапур"),
        City("bali", "Asia/Makassar", "ID", "Bali", "Балі", "Бали"),
        City("hongkong", "Asia/Hong_Kong", "HK", "Hong Kong", "Гонконг", "Гонконг"),
        City("beijing", "Asia/Shanghai", "CN", "Beijing", "Пекін", "Пекин"),
        City("seoul", "Asia/Seoul", "KR", "Seoul", "Сеул", "Сеул"),
        City("tokyo", "Asia/Tokyo", "JP", "Tokyo", "Токіо", "Токио"),
        City("sydney", "Australia/Sydney", "AU", "Sydney", "Сідней", "Сидней"),
        City("auckland", "Pacific/Auckland", "NZ", "Auckland", "Окленд", "Окленд"),
        City("honolulu", "Pacific/Honolulu", "US", "Honolulu", "Гонолулу", "Гонолулу"),
        City("losangeles", "America/Los_Angeles", "US", "Los Angeles", "Лос-Анджелес", "Лос-Анджелес"),
        City("vancouver", "America/Vancouver", "CA", "Vancouver", "Ванкувер", "Ванкувер"),
        City("denver", "America/Denver", "US", "Denver", "Денвер", "Денвер"),
        City("chicago", "America/Chicago", "US", "Chicago", "Чикаго", "Чикаго"),
        City("mexico", "America/Mexico_City", "MX", "Mexico City", "Мехіко", "Мехико"),
        City("newyork", "America/New_York", "US", "New York", "Нью-Йорк", "Нью-Йорк"),
        City("miami", "America/New_York", "US", "Miami", "Маямі", "Майами"),
        City("toronto", "America/Toronto", "CA", "Toronto", "Торонто", "Торонто"),
        City("saopaulo", "America/Sao_Paulo", "BR", "São Paulo", "Сан-Паулу", "Сан-Паулу"),
        City("buenosaires", "America/Argentina/Buenos_Aires", "AR", "Buenos Aires", "Буенос-Айрес", "Буэнос-Айрес"),
        City("capetown", "Africa/Johannesburg", "ZA", "Cape Town", "Кейптаун", "Кейптаун"),
        City("nairobi", "Africa/Nairobi", "KE", "Nairobi", "Найробі", "Найроби"),
    )

    private val byId = all.associateBy { it.id }

    fun byId(id: String): City? = byId[id]

    /** Подсказки, когда список пуст. */
    val suggestions = listOf("london", "warsaw", "newyork", "dubai", "tokyo")

    /** Разница с местным временем в минутах (бывает дробная: Индия +3:30 и т. п.). */
    fun offsetMinutes(city: City, now: ZonedDateTime): Int {
        val there = now.withZoneSameInstant(city.zoneId).offset.totalSeconds
        return (there - now.offset.totalSeconds) / 60
    }

    /** Разница по календарю: −1 вчера, 0 сегодня, +1 завтра. */
    fun dayDiff(city: City, now: ZonedDateTime): Int {
        val there = now.withZoneSameInstant(city.zoneId).toLocalDate()
        return (there.toEpochDay() - now.toLocalDate().toEpochDay()).toInt()
    }

    /** «+2 ч», «−7 ч», «+3:30», «0» — без локализации, только знак и числа. */
    fun offsetLabel(min: Int): String {
        if (min == 0) return "0"
        val sign = if (min > 0) "+" else "−"
        val a = kotlin.math.abs(min)
        val h = a / 60
        val m = a % 60
        return if (m == 0) "$sign$h" else "$sign$h:" + m.toString().padStart(2, '0')
    }
}
