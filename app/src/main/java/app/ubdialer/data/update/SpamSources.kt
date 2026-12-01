package app.ubdialer.data.update

enum class FeedFormat { TELEPH0NE_CSV, JSON_NUMBER_ARRAY }

data class SpamSourceDef(
    val id: String,
    val name: String,
    val url: String,
    val license: String,
    val attributionUrl: String,
    val coverage: String,
    val format: FeedFormat
)

/**
 * Free, openly licensed lists UB Dialer can download. Both are community data: entries are
 * reports, not legal findings, and a number missing from a list is not proof that it is safe.
 *
 * There is no open list for Bangladesh or India that we could verify, so none is included.
 */
object SpamSources {
    val all: List<SpamSourceDef> = listOf(
        SpamSourceDef(
            id = "teleph0ne",
            name = "Teleph0ne spam list",
            url = "https://raw.githubusercontent.com/rafgomindo/teleph0ne-spam-list/main/spam_list.csv",
            license = "ODbL 1.0",
            attributionUrl = "https://github.com/rafgomindo/teleph0ne-spam-list",
            coverage = "United States (from FTC complaints) plus telemarketing ranges for France, Spain, Chile, Peru and Brazil",
            format = FeedFormat.TELEPH0NE_CSV
        ),
        SpamSourceDef(
            id = "ph-scam-db",
            name = "PH Scam DB (blocklist)",
            url = "https://wgtechlabs.com/ph-scam-db/data/blocklist.json",
            license = "MIT",
            attributionUrl = "https://github.com/wgtechlabs/ph-scam-db",
            coverage = "Philippines",
            format = FeedFormat.JSON_NUMBER_ARRAY
        )
    )
}
