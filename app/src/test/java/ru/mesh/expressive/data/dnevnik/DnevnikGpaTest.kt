package ru.mesh.expressive.data.dnevnik

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.mesh.expressive.data.model.MarkItem
import ru.mesh.expressive.data.model.RoundingLimits
import ru.mesh.expressive.data.model.SubjectSummary
import ru.mesh.expressive.util.MarkCalculatorEngine
import ru.mesh.expressive.util.VirtualMark

class DnevnikGpaTest {

    @Test
    fun weightedAverageIgnoresNonNumericMarks() {
        val subject = SubjectSummary(
            subject = "Математика",
            marks = listOf(
                mark(value = 5, weight = 1.0),
                mark(value = 0, raw = "З", weight = 1.0),
                mark(value = 4, weight = 3.0)
            )
        )

        assertEquals(4.5, subject.getEffectiveAverage(showWeighted = false), 0.0001)
        assertEquals(4.25, subject.getEffectiveAverage(showWeighted = true), 0.0001)
    }

    @Test
    fun onlyNonNumericMarksFallBackToServerAverage() {
        val subject = SubjectSummary(
            subject = "История",
            averageMark = 4.33,
            marks = listOf(
                mark(value = 0, raw = "ОСВ"),
                mark(value = 0, raw = "Н/А"),
                mark(value = 0, raw = "незачёт")
            )
        )

        assertEquals(4.33, subject.getEffectiveAverage(showWeighted = false), 0.0001)
        assertEquals(4.33, subject.getEffectiveAverage(showWeighted = true), 0.0001)
    }

    @Test
    fun zeroTotalWeightDoesNotDivideByZero() {
        val subject = SubjectSummary(
            subject = "Физика",
            averageMark = 4.4,
            marks = listOf(
                mark(value = 5, weight = 0.0),
                mark(value = 4, weight = 0.0)
            )
        )

        val average = subject.getEffectiveAverage(showWeighted = true)
        assertTrue(average.isFinite())
        assertEquals(4.4, average, 0.0001)
    }

    @Test
    fun calculatorHandlesEmptyMarksWithoutDivisionByZero() {
        val subject = SubjectSummary(subject = "Пустой предмет")

        val result = MarkCalculatorEngine.calculate(
            subject = subject,
            existingMarks = MarkCalculatorEngine.buildInitialExistingMarks(subject),
            virtualMarks = emptyList(),
            showWeighted = true,
            limits = RoundingLimits()
        )

        assertEquals(0.0, result.baseAverage, 0.0001)
        assertEquals(0.0, result.simAverage, 0.0001)
        assertEquals(0.0, result.totalWeight, 0.0001)
        assertEquals(0, result.baseFinalMark)
    }

    @Test
    fun calculatorCountsOnlyNumericMarksInGpa() {
        val subject = SubjectSummary(
            subject = "Математика",
            marks = listOf(
                mark(value = 5, weight = 1.0),
                mark(value = 0, raw = "З", weight = 1.0),
                mark(value = 3, weight = 1.0)
            )
        )

        val result = MarkCalculatorEngine.calculate(
            subject = subject,
            existingMarks = MarkCalculatorEngine.buildInitialExistingMarks(subject),
            virtualMarks = listOf(VirtualMark(id = 1, value = 5, weight = 1.0)),
            showWeighted = true,
            limits = RoundingLimits()
        )

        // (5 + 3 + 5) / 3 без учёта «З»
        assertEquals(13.0 / 3.0, result.simAverage, 0.0001)
        assertEquals(3.0, result.totalWeight, 0.0001)
    }

    private fun mark(value: Int, weight: Double = 1.0, raw: String = value.toString()) =
        MarkItem(
            id = "$value-$raw-$weight",
            subject = "Предмет",
            subjectId = 1L,
            value = value,
            rawValue = raw,
            weight = weight
        )
}
