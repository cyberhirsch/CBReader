/*
 *  This file is part of Seeneva Android Reader
 *
 *  This program is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 *
 *  This program is distributed in the hope that it will be useful,
 *  but WITHOUT ANY WARRANTY; without even the implied warranty of
 *  MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *  GNU General Public License for more details.
 *
 *  You should have received a copy of the GNU General Public License
 *  along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package app.seeneva.reader.data

/**
 * Series name and publication date of a comic book.
 *
 * @param series series name, e.g. "Heavy Metal"
 * @param pubDate publication date as `year * 100 + month` (month is 0 if unknown), e.g. 197711
 */
data class Publication(val series: String?, val pubDate: Int?) {
    companion object {
        private val MONTHS = listOf(
            "jan", "feb", "mar", "apr", "may", "jun",
            "jul", "aug", "sep", "oct", "nov", "dec"
        )

        // A year between 1900 and 2099 which is not a part of a longer number
        private val YEAR = Regex("""(?<!\d)(19|20)\d{2}(?!\d)""")

        // Month number right after the year: 1977-11, 1977_11, 1977.11
        private val MONTH_AFTER_YEAR = Regex("""^[-_. ](0[1-9]|1[0-2])(?!\d)""")

        private val MONTH_NAME =
            Regex(
                """(?<![a-z])(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)""" +
                        """(uary|ruary|ch|il|e|y|ust|t|tember|ober|ember)?(?![a-z])"""
            )

        // Issue or volume marker: "006", "#12", "v01", "Vol.01", "No.01"
        private val ISSUE =
            Regex("""(?<![a-z\d])(#\s*\d+|\d{2,}|(v|vol|no|issue)\.?\s*\d+)(?!\d)""")

        private val SEPARATORS = Regex("""[\s_]+""")

        private val TRAILING_JUNK = Regex("""[\s\-_.,(\[#]+$""")

        /**
         * Get publication from comic book metadata, with the comic book title as a fallback
         * @param title comic book title. Usually it is a file name without extension
         * @param metaSeries series from ComicInfo.xml if any
         * @param metaYear year from ComicInfo.xml if any
         * @param metaMonth month from ComicInfo.xml if any
         */
        fun resolve(
            title: String,
            metaSeries: String? = null,
            metaYear: Int? = null,
            metaMonth: Int? = null
        ): Publication {
            val parsed = parse(title)

            val series = metaSeries?.trim()?.takeIf { it.isNotEmpty() } ?: parsed.series

            val pubDate = if (metaYear != null && metaYear in 1000..9999) {
                metaYear * 100 + (metaMonth?.takeIf { it in 1..12 } ?: 0)
            } else {
                parsed.pubDate
            }

            return Publication(series, pubDate)
        }

        /**
         * Try to guess series and publication date from a comic book [title]
         */
        fun parse(title: String): Publication {
            val lower = title.lowercase()

            val yearMatch = YEAR.find(lower)

            val pubDate = yearMatch?.let { match ->
                val year = match.value.toInt()

                val month = MONTH_AFTER_YEAR.find(lower.substring(match.range.last + 1))
                    ?.groupValues?.get(1)?.toInt()
                    ?: MONTH_NAME.find(lower)?.groupValues?.get(1)?.let { MONTHS.indexOf(it) + 1 }
                    ?: 0

                year * 100 + month
            }

            // Series is everything before the year or before the first issue number
            val seriesEnd = listOfNotNull(
                yearMatch?.range?.first,
                ISSUE.find(lower)?.range?.first
            ).minOrNull() ?: title.length

            val series = title.substring(0, seriesEnd)
                .replace(SEPARATORS, " ")
                .replace(TRAILING_JUNK, "")
                .trim()
                .takeIf { it.isNotEmpty() }

            return Publication(series, pubDate)
        }
    }
}
