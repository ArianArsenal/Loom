package com.example.loom

import com.example.loom.data.backup.DailyCsv
import com.example.loom.data.local.entity.DailyRecord
import org.junit.Assert.assertEquals
import org.junit.Test

class DailyCsvTest {
    @Test fun oneRowPerDayOldestFirstBlanksForMissingValues() {
        val csv = DailyCsv.build(listOf(
            DailyRecord(dateId = "2026-12-02", calories = 2100, protein = 140, waterIntakeMl = 2500, sleepHours = 7.5f, sleepRating = 4, weightLogKg = 72.3f),
            DailyRecord(dateId = "2026-12-01", calories = 1800)
        )).trim().lines()
        assertEquals(DailyCsv.HEADER, csv[0])
        assertEquals("2026-12-01,1800,0,0,0,0,,,", csv[1])
        assertEquals("2026-12-02,2100,140,0,0,2500,7.5,4,72.3", csv[2])
    }
}
