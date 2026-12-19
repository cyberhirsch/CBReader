/*
 * This file is part of Seeneva Android Reader
 * Copyright (C) 2021 Sergei Solodovnikov
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package app.seeneva.reader.data.source.local.db

import android.content.Context
import androidx.annotation.VisibleForTesting
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import app.seeneva.reader.data.Publication
import app.seeneva.reader.data.entity.*
import app.seeneva.reader.data.source.local.db.converters.InstantLongConverter
import app.seeneva.reader.data.source.local.db.converters.UriStringConverter
import app.seeneva.reader.data.source.local.db.dao.*
import app.seeneva.reader.data.source.local.db.entity.ComicPageObjectText
import app.seeneva.reader.data.source.local.db.entity.TaggedComicBook
import java.util.concurrent.Executor

private const val DB_VERSION = 2
private const val DB_NAME = "reader_data.db"

@Database(
    version = DB_VERSION,
    entities = [
        ComicBook::class,
        ComicBookPage::class,
        ComicRackMetadata::class,
        ComicRackPageMetadata::class,
        ComicTag::class,
        TaggedComicBook::class,
        ComicPageObject::class,
        ComicPageObjectText::class,
    ]
)
@TypeConverters(
    value = [UriStringConverter::class,
        InstantLongConverter::class]
)
internal abstract class ComicDatabase : RoomDatabase() {
    abstract fun comicBookSource(): ComicBookSource

    abstract fun comicBookPageSource(): ComicBookPageSource

    abstract fun comicBookPageObjectSource(): ComicPageObjectSource

    abstract fun comicRackMetadataSource(): ComicRackMetadataSource

    abstract fun comicRackPageMetadataSource(): ComicRackPageMetadataSource

    abstract fun comicTagSource(): ComicTagSource

    abstract fun taggedComicBookSource(): TaggedComicBookSource

    companion object {
        @Volatile
        private var dbInstance: ComicDatabase? = null

        /**
         * Get database instance
         * @param context
         * @param queryExecutor
         * @param inMemory create inMemory database
         */
        fun instance(
            context: Context,
            queryExecutor: Executor,
            inMemory: Boolean = false
        ): ComicDatabase {
            if (dbInstance == null) {
                synchronized(this) {
                    if (dbInstance == null) {
                        val klass = ComicDatabase::class.java

                        dbInstance = if (inMemory) {
                            Room.inMemoryDatabaseBuilder(context, klass)
                        } else {
                            Room.databaseBuilder(context, klass, DB_NAME)
                        }.addMigrations(MIGRATION_1_2).setQueryExecutor(queryExecutor).build()
                    }
                }
            }

            return requireNotNull(dbInstance)
        }

        /**
         * Add series and publication date columns and fill them for already added comic books
         */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val book = ComicBook.TABLE_NAME
                val meta = ComicRackMetadata.TABLE_NAME

                db.execSQL("ALTER TABLE $book ADD COLUMN ${ComicBook.COLUMN_SERIES} TEXT")
                db.execSQL("ALTER TABLE $book ADD COLUMN ${ComicBook.COLUMN_PUB_DATE} INTEGER")

                db.query(
                    """SELECT $book.${ComicBook.COLUMN_ID}, $book.${ComicBook.COLUMN_DISPLAY_NAME},
                        |$meta.${ComicRackMetadata.COLUMN_SERIES}, $meta.${ComicRackMetadata.COLUMN_YEAR},
                        |$meta.${ComicRackMetadata.COLUMN_MONTH}
                        |FROM $book LEFT JOIN $meta
                        |ON $meta.${ComicRackMetadata.COLUMN_BOOK_ID} = $book.${ComicBook.COLUMN_ID}""".trimMargin()
                ).use { cursor ->
                    while (cursor.moveToNext()) {
                        val publication = Publication.resolve(
                            cursor.getString(1),
                            if (cursor.isNull(2)) null else cursor.getString(2),
                            if (cursor.isNull(3)) null else cursor.getInt(3),
                            if (cursor.isNull(4)) null else cursor.getInt(4)
                        )

                        db.execSQL(
                            "UPDATE $book SET ${ComicBook.COLUMN_SERIES} = ?, ${ComicBook.COLUMN_PUB_DATE} = ? WHERE ${ComicBook.COLUMN_ID} = ?",
                            arrayOf<Any?>(publication.series, publication.pubDate, cursor.getLong(0))
                        )
                    }
                }
            }
        }

        @VisibleForTesting
        internal fun closeInstance() {
            synchronized(this) {
                dbInstance?.close()
                dbInstance = null
            }
        }
    }
}