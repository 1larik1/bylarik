package ua.otboi.app.i18n

import android.content.Context
import java.util.Locale

/**
 * Все тексты интерфейса. Язык берётся из системы (или из «Язык приложения» в настройках Android 13+):
 * украинский, русский, для остальных — английский.
 */
object L {
    @Volatile
    var s: Strings = En
        private set

    fun init(ctx: Context) {
        val lang = try {
            ctx.resources.configuration.locales[0].language
        } catch (_: Exception) {
            Locale.getDefault().language
        }
        s = pick(lang)
    }

    fun pick(lang: String): Strings = when (lang) {
        "uk" -> Uk
        "ru" -> Ru
        else -> En
    }

    val all: List<Strings> get() = listOf(Uk, Ru, En)
}

/** Короткий доступ: T.save, T.tabAlarms … */
val T: Strings get() = L.s

abstract class Strings {
    abstract val code: String
    abstract val locale: Locale

    // Навигация
    abstract val tabAlarms: String
    abstract val tabNews: String
    abstract val tabPlace: String
    abstract val tabMore: String

    // Статус тревоги
    abstract val statusNoPlace: String
    abstract val statusNoData: String
    abstract val statusClear: String
    abstract fun statusAlert(dur: String): String
    abstract fun statusAlertPart(dur: String): String
    abstract val statusNearby: String
    abstract fun backupNotice(source: String): String

    // Главный экран
    abstract val nextWake: String
    abstract val alarmsOff: String
    abstract val alarmsOffHint: String
    abstract val emptyAlarms: String
    abstract val emptyAlarmsHint: String
    abstract val addAlarm: String
    abstract fun nightProgress(pct: Int): String
    abstract fun alertSkipNote(time: String): String
    abstract fun alertWaitNote(time: String): String
    abstract fun permsMissing(n: Int): String
    abstract val permsMissingHint: String
    abstract val latestAlertNews: String
    abstract val newsTeaserEmpty: String
    abstract val yourPlace: String

    // Ожидание отбоя
    abstract val wakeDelayed: String
    abstract val waitImmediate: String
    abstract val waitWithinMinute: String
    abstract fun waitAfter(min: Int): String
    abstract fun clearAt(clear: String, ring: String): String
    abstract val canSleep: String
    abstract val untilWord: String
    abstract fun maxWaitLeft(h: Int, left: String): String
    abstract val aboutAlert: String
    abstract val noNewsYet: String
    abstract val wakeNow: String
    abstract val notToday: String

    // Дни и время
    abstract val daysShort: List<String>
    abstract val weekdaysRange: String
    abstract val weekendShort: String
    abstract val everyDay: String
    abstract val once: String
    abstract fun dur(days: Long, hours: Long, minutes: Long): String
    abstract val lessThanMinute: String
    abstract fun inTime(dur: String): String
    abstract val justNow: String
    abstract fun minAgo(m: Long): String
    abstract fun hoursAgo(h: Long): String
    abstract val today: String
    abstract val tomorrow: String
    abstract val dayMonthPattern: String

    // Правило на тревогу
    abstract val ruleAfterTitle: String
    abstract val ruleAfterHint: String
    abstract val ruleAfterDesc: String
    abstract val ruleSkipTitle: String
    abstract val ruleSkipHint: String
    abstract val ruleSkipDesc: String
    abstract val ruleAlwaysTitle: String
    abstract val ruleAlwaysHint: String
    abstract val ruleAlwaysDesc: String

    // Редактор будильника
    abstract val newAlarm: String
    abstract val editAlarm: String
    abstract val daysLabel: String
    abstract val presetWeekdays: String
    abstract val presetWeekend: String
    abstract val presetEveryDay: String
    abstract val presetOnce: String
    abstract val ifAlertLabel: String
    abstract val save: String
    abstract val deleteAlarm: String
    abstract val soundLabel: String
    abstract val soundDefault: String
    abstract val soundVibrationOnly: String
    abstract val soundFromPhone: String
    abstract val soundFromFile: String
    abstract val soundPickTitle: String
    abstract val preview: String
    abstract val stop: String
    abstract val gradual: String
    abstract val gradualOn: String
    abstract val gradualOff: String
    abstract val vibration: String
    abstract val soundFileGone: String

    // Выбор места
    abstract val yourOblast: String
    abstract val regionDistrict: String
    abstract val regionCommunity: String
    abstract val regionOblastSub: String
    abstract val regionNow: String
    abstract val searchOblast: String
    abstract val searchDistrict: String
    abstract val searchCommunity: String
    abstract val wholeOblast: String
    abstract val wholeOblastHint: String
    abstract val wholeDistrict: String
    abstract val wholeDistrictHint: String
    abstract val loadingDistricts: String
    abstract fun loadFailed(e: String): String
    abstract val retry: String
    abstract val back: String

    // Новости
    abstract val newsTitle: String
    abstract val noChannels: String
    abstract fun updatedAgo(ago: String): String
    abstract val refresh: String
    abstract val filterAlerts: String
    abstract val filterAll: String
    abstract val loading: String
    abstract val emptyAlerts: String
    abstract val emptyAll: String
    abstract val addChannelsHint: String

    // «Ещё»
    abstract val moreTitle: String
    abstract val secAppearance: String
    abstract val themeLabel: String
    abstract val digitsLabel: String
    abstract fun digitName(id: String): String
    abstract fun themeName(id: String): String
    abstract val secAlert: String
    abstract val whenAfterClear: String
    abstract val immediately: String
    abstract fun afterMin(n: Int): String
    abstract val economyTitle: String
    abstract val economyOn: String
    abstract val economyOff: String
    abstract val maxWait: String
    abstract fun hours(n: Int): String
    abstract val maxWaitHint: String
    abstract val neighborsTitle: String
    abstract val neighborsHint: String
    abstract fun sourcesHint(backup: String): String
    abstract val secAlarm: String
    abstract val snoozeFor: String
    abstract fun minutes(n: Int): String
    abstract val secWeather: String
    abstract val weatherToggle: String
    abstract val weatherToggleHint: String
    abstract val secChannels: String
    abstract val channelPlaceholder: String
    abstract val add: String
    abstract val errPrivate: String
    abstract val errNotChannel: String
    abstract val errExists: String
    abstract val channelsHint: String
    abstract fun deleteChannel(ch: String): String
    abstract val secReady: String
    abstract val allSet: String
    abstract val allow: String
    abstract val done: String
    abstract val vendorHint: String
    abstract val openAppSettings: String
    abstract fun permTitle(key: String): String
    abstract fun permHint(key: String): String
    abstract val secTest: String
    abstract val testButton: String
    abstract fun testToast(t: String): String
    abstract val testHint: String
    abstract val secWidget: String
    abstract val widgetHint: String
    abstract val widgetAdd: String
    abstract val widgetAdded: String
    abstract val widgetManual: String
    abstract val secVersion: String
    abstract val checking: String
    abstract val upToDate: String
    abstract val checkUpdates: String
    abstract val updateLabel: String
    abstract fun updateAvailable(v: String): String
    abstract fun downloading(p: Int): String
    abstract val openingInstaller: String
    abstract val needInstallPermission: String
    abstract val updateButton: String
    abstract val tryAgain: String
    abstract val settingsKept: String
    abstract val updateLater: String
    abstract val updateLaterHint: String
    abstract fun updErrCheck(m: String): String
    abstract val updErrNoReleases: String
    abstract fun updErrHttp(c: Int): String
    abstract val updErrBadFile: String
    abstract val updErrOff: String
    abstract fun updErrDownload(m: String): String
    abstract fun updErrInstall(m: String): String
    abstract val updErrCorrupt: String
    abstract val updErrSignature: String
    abstract val updErrInstaller: String
    abstract fun updErrNotInstalled(m: String): String
    abstract val secLog: String
    abstract val logEmpty: String
    abstract val deleteApp: String
    abstract val deleteAppHint: String
    abstract val deleteConfirmTitle: String
    abstract val deleteConfirmText: String
    abstract val cancel: String
    abstract val delete: String
    abstract fun footer(version: String): String

    // Экран звонка
    abstract val timeToGetUp: String
    abstract fun alarmLabel(label: String): String
    abstract val dismiss: String
    abstract val ringOpen: String
    abstract fun snoozeBtn(n: Int): String
    abstract val testWord: String

    // Уведомления
    abstract val chRing: String
    abstract val chRingDesc: String
    abstract val chWait: String
    abstract val chWaitDesc: String
    abstract val chInfo: String
    abstract val chInfoDesc: String
    abstract val nChecking: String
    abstract fun nCheckingFor(label: String): String
    abstract fun nWaitTitle(label: String): String
    abstract fun nWaitClear(clear: String, ring: String): String
    abstract fun nNotLater(t: String): String
    abstract fun nSkippedTitle(label: String): String
    abstract fun nSkippedText(place: String): String
    abstract val nSnoozedTitle: String
    abstract fun nSnoozedText(t: String): String
    abstract fun nTimeoutTitle(label: String): String
    abstract val nTimeoutText: String
    abstract fun nUpdateTitle(v: String): String
    abstract val nUpdateText: String

    // Почему будильник зазвонил
    abstract val rNoAlert: String
    abstract val rTestNoAlert: String
    abstract fun rUnknown(why: String): String
    abstract val rAlways: String
    abstract fun rClear(t: String): String
    abstract val rDeadline: String
    abstract val rSnoozed: String
    abstract val rWakeNow: String

    // Журнал
    abstract val lDeleted: String
    abstract fun lAlreadyRinging(l: String): String
    abstract fun lAlreadyWaiting(l: String): String
    abstract fun lSkip(l: String): String
    abstract fun lWait(l: String, t: String): String
    abstract fun lClear(l: String, t: String): String
    abstract fun lAlertAgain(l: String): String
    abstract fun lResume(l: String): String
    abstract fun lCancelled(l: String): String
    abstract fun lRing(l: String, r: String): String
    abstract fun lAutoStop(l: String): String
    abstract fun lDismissed(l: String): String
    abstract fun lSnoozed(l: String, t: String): String
    abstract fun lServiceError(e: String): String
    abstract fun lStartFail(e: String): String
    abstract fun lBackup(l: String, source: String): String
    abstract val lNoSound: String
    abstract fun lTest(t: String): String
    abstract fun lUpdAvailable(v: String): String
    abstract val lUpdInstalling: String
    abstract val lUpdInstalled: String
    abstract fun lUpdFailed(m: String): String

    // 1.4.1: описание, напоминания, мелодии, время, выключение, меню «Ещё»
    abstract val labelSection: String
    abstract val labelPlaceholder: String
    abstract val noteSection: String
    abstract val notePlaceholder: String
    abstract val remindLabel: String
    abstract val remindOff: String
    abstract fun remindChip(min: Int): String
    abstract fun remindHint(min: Int): String
    abstract val skipNextTitle: String
    abstract fun skipNextHint(whenText: String): String
    abstract fun rowSkipped(whenText: String): String
    abstract val timeTapHint: String
    abstract val timeDialogTitle: String
    abstract val timeWheels: String
    abstract val timeKeyboard: String
    abstract val hoursWord: String
    abstract val minutesWord: String
    abstract val timeInvalid: String
    abstract val soundPickerTitle: String
    abstract val soundBuiltIn: String
    abstract val soundOther: String
    abstract fun melodyName(id: String): String
    abstract val chRemind: String
    abstract val chRemindDesc: String
    abstract fun remindTitle(time: String, label: String): String
    abstract fun remindSoon(left: String): String
    abstract fun remindSleep(left: String): String
    abstract fun noteLine(note: String): String
    abstract val skipThisTime: String
    abstract fun lSkippedOnce(title: String): String
    abstract val noteTitle: String
    abstract val slideToStop: String
    abstract val holdToStop: String
    abstract val mathTitle: String
    abstract val mathWrong: String
    abstract val shakeTitle: String
    abstract fun shakeLeft(n: Int): String
    abstract val previewBanner: String
    abstract val grpLook: String
    abstract val grpAlarm: String
    abstract val grpOther: String
    abstract val menuReady: String
    abstract val menuThemes: String
    abstract val menuDigits: String
    abstract val menuWidget: String
    abstract val menuDismiss: String
    abstract val menuAlert: String
    abstract val menuWeather: String
    abstract val menuChannels: String
    abstract val menuTest: String
    abstract val menuVersion: String
    abstract val menuLog: String
    abstract val readyOk: String
    abstract fun readyMissing(n: Int): String
    abstract val on: String
    abstract val off: String
    abstract fun alertSummary(delay: String, hours: Int): String
    abstract fun logCount(n: Int): String
    abstract val widgetShapeLabel: String
    abstract fun shapeName(id: String): String
    abstract val widgetRoundHint: String
    abstract fun dismissName(id: String): String
    abstract fun dismissDesc(id: String): String
    abstract val dismissTry: String
    abstract val dismissNotifHint: String

    // 1.4.2: голос при звонке
    abstract fun vGreeting(hour: Int): String
    abstract fun vNow(time: String): String
    abstract fun vLabel(label: String): String
    abstract fun vNote(note: String): String
    abstract val vNoAlert: String
    abstract val vAlertNow: String
    abstract val vAlertNear: String
    abstract fun vTemp(n: Int): String
    abstract fun vWeather(temp: String, feels: String, sky: String): String
    abstract val menuVoice: String
    abstract val voiceToggle: String
    abstract val voiceToggleHint: String
    abstract val voiceWeatherT: String
    abstract val voiceAlertT: String
    abstract val voiceNoteT: String
    abstract val voiceRepeatT: String
    abstract val voiceRepeatHint: String
    abstract val voiceListen: String
    abstract val voiceSample: String
    abstract val voiceEnglishOnly: String
    abstract val voiceNoEngine: String
    abstract val voiceTtsSettings: String
    abstract val voiceVibrationHint: String
    abstract val lVoiceFail: String
    abstract val voiceOn: String
    abstract val voiceOff: String

    // 1.4.3: таймер и секундомер
    abstract val tabTimer: String
    abstract val segTimer: String
    abstract val segStopwatch: String
    abstract val unitH: String
    abstract val unitM: String
    abstract val unitS: String
    abstract val quickStart: String
    abstract val timerSoundLabel: String
    abstract val cStart: String
    abstract val cPause: String
    abstract val cResume: String
    abstract val cReset: String
    abstract val cLap: String
    abstract fun plusMin(n: Int): String
    abstract fun timerEndsAt(time: String): String
    abstract val timerPausedLabel: String
    abstract fun timerOf(total: String): String
    abstract fun timerLeft(left: String): String
    abstract val timerDoneTitle: String
    abstract fun timerDone(total: String): String
    abstract fun lapN(n: Int): String
    abstract val chTimer: String
    abstract val chTimerDesc: String
    abstract val swNotifTitle: String
    abstract fun swPaused(t: String): String
    abstract val timerNotifTitle: String
    abstract val timerPausedTitle: String

    // 1.4.4: контроль подъёма и мировые часы
    abstract val wcTitle: String
    abstract val wcButton: String
    abstract fun wcHint(sec: Int): String
    abstract fun wcLogScheduled(time: String): String
    abstract fun wcLogOk(time: String): String
    abstract val wcLogMissed: String
    abstract val rWakeCheck: String
    abstract val menuWakeCheck: String
    abstract val wcToggle: String
    abstract val wcToggleHint: String
    abstract val wcAfter: String
    abstract val wcWait: String
    abstract fun wcSec(n: Int): String
    abstract val wcExplain: String
    abstract val tabClock: String
    abstract val segWorld: String
    abstract val worldAdd: String
    abstract val worldEdit: String
    abstract val worldEmpty: String
    abstract val worldSearch: String
    abstract val worldNothing: String
    abstract val worldSame: String
    abstract fun worldOffset(label: String): String
    abstract fun worldDay(diff: Int): String
    abstract val worldLocal: String

    // 1.4.5: отложенный будильник, виды виджета, музыка из Spotify / YouTube Music
    abstract val snoozedLabel: String
    abstract fun snoozedLine(label: String, left: String): String
    abstract val snoozeOff: String
    abstract val snoozeOffShort: String
    abstract fun nSnoozedUntil(time: String): String
    abstract fun nSnoozedOf(label: String): String
    abstract fun lSnoozeOff(label: String): String
    abstract val wSnoozed: String
    abstract fun widgetStyleHint(id: String): String?
    abstract fun musicKind(kind: String): String
    abstract fun musicFrom(name: String): String
    abstract fun musicNotInstalled(name: String): String
    abstract fun musicHowTo(app: String): String
    abstract val musicLinkHint: String
    abstract val musicPaste: String
    abstract val musicLoadingTitle: String
    abstract fun musicWrongApp(found: String, want: String): String
    abstract fun musicBadLink(name: String): String
    abstract fun musicNote(sec: Int): String
    abstract val musicCheck: String
    abstract val musicUse: String
    abstract fun musicCheckTitle(name: String): String
    abstract fun musicCheckOpening(name: String): String
    abstract val musicCheckWaiting: String
    abstract val musicCheckOk: String
    abstract fun musicCheckFail(name: String): String
    abstract val musicCheckStop: String
    abstract fun lMusicOn(name: String): String
    abstract fun lMusicFallback(name: String): String

    // 1.4.7: окно «Сигнал будильника» со вкладками и «Поделиться» → bylarik
    abstract val tabMelodies: String
    abstract val soundCurrent: String
    abstract val musicMine: String
    abstract val musicEmpty: String
    abstract val musicAdd: String
    abstract fun musicShareHint(name: String): String
    abstract fun musicOpenApp(name: String): String
    abstract val musicPasteLink: String
    abstract val musicSearch: String
    abstract fun musicSearchTitle(name: String): String
    abstract val musicSearchHint: String
    abstract fun musicSearchNote(name: String): String
    abstract val musicSearchGo: String
    abstract val musicActions: String
    abstract val musicRemove: String
    abstract val shareAdded: String
    abstract val shareNotMusic: String
    abstract val shareSetFor: String
    abstract val shareNoAlarms: String

    // Виджет
    abstract val wWaiting: String
    abstract val wPickPlace: String

    // Ошибки сети и источников
    abstract val eNoInternet: String
    abstract val eTimeout: String
    abstract val eNoConnection: String
    abstract val eSsl: String
    abstract val eBadResponse: String
    abstract fun eGeneric(name: String): String
    abstract val eNoPlace: String
    abstract val eBusy: String
    abstract fun eCode(c: Int): String
    abstract val eRegionsEmpty: String
    abstract fun eBackup(m: String): String
    abstract fun eBackupUnknown(name: String): String
    abstract val tgPrivate: String
    abstract val tgNoChannel: String
    abstract fun tgCode(c: Int): String
    abstract val tgNoPosts: String

    // Погода
    abstract fun weatherTitle(city: String): String
    abstract fun feels(t: String): String
    abstract fun precip(p: Int): String
    abstract fun wind(v: Int): String
    abstract fun weatherCode(c: Int): String
    abstract val wearTitle: String
    abstract fun wearBand(band: Int): String
    abstract val wearUmbrella: String
    abstract val wearWaterproof: String
    abstract val wearWind: String
    abstract val wearSun: String
    abstract val wearLayers: String
    abstract val weatherLoading: String
    abstract val weatherFailed: String

    // Места
    open fun oblastName(id: Int, ukName: String): String = ukName
    open fun shortPlace(name: String): String = name
        .replace("територіальна громада", "громада")
        .replace(" область", " обл.")
        .replace(" район", " р-н")
        .trim()
    open fun cityName(ukCity: String, enCity: String): String = ukCity
}
