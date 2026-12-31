package com.prof18.feedflow.database

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.prof18.feedflow.db.FeedFlowDB
import kotlin.test.Test
import kotlin.test.assertEquals

class ReadDateMigrationTest {

    @Test
    fun `migration keeps articles and dates only what is read from then on`() {
        JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY).use { driver ->
            FeedFlowDB.Schema.create(driver)
            driver.execute(null, "DROP TRIGGER set_read_at_on_read;", 0)
            driver.execute(null, "ALTER TABLE feed_item DROP COLUMN read_at;", 0)
            driver.insertArticle(id = "read-before", isRead = 1)
            driver.insertArticle(id = "unread", isRead = 0)

            FeedFlowDB.Schema.migrate(driver, oldVersion = 38, newVersion = 39)
            driver.execute(null, "UPDATE feed_item SET is_read = 1;", 0)

            assertEquals(2, driver.count("is_read = 1"))
            assertEquals(1, driver.count("url_hash = 'read-before' AND read_at IS NULL"))
            assertEquals(1, driver.count("url_hash = 'unread' AND read_at > 1700000000000"))
        }
    }

    private fun JdbcSqliteDriver.insertArticle(id: String, isRead: Int) {
        execute(
            null,
            "INSERT INTO feed_item(url_hash, url, feed_source_id, is_read) VALUES ('$id', 'url', 'source', $isRead);",
            0,
        )
    }

    private fun JdbcSqliteDriver.count(where: String): Long? = executeQuery(
        identifier = null,
        sql = "SELECT COUNT(*) FROM feed_item WHERE $where;",
        mapper = { cursor -> QueryResult.Value(cursor.getLong(0)) },
        parameters = 0,
    ).value
}
