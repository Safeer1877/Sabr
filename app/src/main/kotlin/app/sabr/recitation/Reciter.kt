package app.sabr.recitation

/** Who recites. [folder] is their place at everyayah.com, where every ayah is one file. */
enum class Reciter(val folder: String, val latin: String, val arabic: String) {
    HUSARY("Husary_64kbps", "Mahmoud Khalil Al-Husary", "محمود خليل الحصري"),
    MINSHAWI("Minshawy_Murattal_128kbps", "Mohamed Siddiq Al-Minshawi", "محمد صديق المنشاوي"),
    ABDUL_BASIT("Abdul_Basit_Murattal_64kbps", "Abdul Basit Abdus-Samad", "عبد الباسط عبد الصمد"),
    ALAFASY("Alafasy_64kbps", "Mishary Rashid Alafasy", "مشاري راشد العفاسي"),
    SUDAIS("Abdurrahmaan_As-Sudais_64kbps", "Abdul Rahman Al-Sudais", "عبد الرحمن السديس"),
    SHURAIM("Saood_ash-Shuraym_64kbps", "Saud Al-Shuraim", "سعود الشريم"),
    MUAIQLY("Maher_AlMuaiqly_64kbps", "Maher Al-Muaiqly", "ماهر المعيقلي"),
    AYYUB("Muhammad_Ayyoub_64kbps", "Muhammad Ayyub", "محمد أيوب"),
    HUDHAIFY("Hudhaify_64kbps", "Ali Al-Hudhaify", "علي الحذيفي"),
    GHAMDI("Ghamadi_40kbps", "Saad Al-Ghamdi", "سعد الغامدي"),
    SHATRI("Abu_Bakr_Ash-Shaatree_64kbps", "Abu Bakr Al-Shatri", "أبو بكر الشاطري"),
    DOSARI("Yasser_Ad-Dussary_128kbps", "Yasser Al-Dosari", "ياسر الدوسري"),

    /** Slow and clear, with room to repeat after him. */
    HUSARY_TEACHER("Husary_Muallim_128kbps", "Al-Husary, to repeat after", "الحصري، المصحف المعلم"),
}
