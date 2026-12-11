package app.flyrecorder.ui.scan

import app.flyrecorder.data.Airports
import app.flyrecorder.data.scan.ImportCandidate
import app.flyrecorder.data.scan.UncertainField
import app.flyrecorder.data.scan.UncertaintyKind
import app.flyrecorder.ui.add.FlightDraft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

class ScanReviewStateTest {
    private val now = Instant.parse("2026-12-11T00:00:00Z")

    private fun sampleCandidates(): List<ImportCandidate> = listOf(
        ImportCandidate(
            id = "QF401-0",
            draft = FlightDraft(
                flightNumber = "QF401",
                date = LocalDate.of(2026, 12, 18),
                from = Airports["SYD"],
                to = Airports["MEL"],
                departure = LocalTime.of(6, 0),
                arrival = LocalTime.of(7, 35),
                seat = "14A",
            ),
            alreadyLogged = false,
        ),
        ImportCandidate(
            id = "QF436-1",
            draft = FlightDraft(
                flightNumber = "QF436",
                date = LocalDate.of(2026, 12, 21),
                from = Airports["MEL"],
                to = Airports["SYD"],
                departure = LocalTime.of(18, 0),
                arrival = LocalTime.of(19, 25),
            ),
            uncertain = setOf(UncertainField.ArrivalTime),
            uncertaintyKind = UncertaintyKind.ArrivalCutOffUsual,
            alreadyLogged = false,
        ),
        ImportCandidate(
            id = "VA812-2",
            draft = FlightDraft(
                flightNumber = "VA812",
                date = LocalDate.of(2026, 12, 1),
                from = Airports["SYD"],
                to = Airports["MEL"],
                departure = LocalTime.of(7, 0),
                arrival = LocalTime.of(8, 30),
            ),
            alreadyLogged = true,
        ),
    )

    @Test fun selectsOnlyUnloggedCandidatesByDefault() {
        val state = initialReviewState(ImportSourceKind.Screenshot, "today, 09:40", "raw", sampleCandidates())
        assertEquals(setOf("QF401-0", "QF436-1"), state.selectedIds)
        assertEquals(2, state.selectedCount)

        val toggled = state.toggle("QF436-1")
        assertEquals(1, toggled.selectedCount)
        assertFalse("QF436-1" in toggled.selectedIds)
    }

    @Test fun updateCandidateClearsUncertaintyAndProducesSaveEntities() {
        val state = initialReviewState(ImportSourceKind.Screenshot, "today, 09:40", "raw", sampleCandidates())
        val confirmed = state.candidates[1].draft.copy(arrival = LocalTime.of(19, 25))
        val updated = state.updateCandidate("QF436-1", confirmed, emptyList())
        val qf436 = updated.candidates.single { it.id == "QF436-1" }
        assertTrue(qf436.uncertain.isEmpty())
        assertNull(qf436.uncertaintyKind)

        val action = updated.resolveSubmit(now) as SubmitAction.SaveEntities
        assertEquals(2, action.entities.size)
        assertEquals("QF", action.entities[0].airlineIata)
        assertEquals("401", action.entities[0].flightNumber)
        assertEquals("436", action.entities[1].flightNumber)
    }

    @Test fun incompleteCandidateTriggersNeedsCompletion() {
        val incomplete = ImportCandidate(
            id = "bcbp-0",
            draft = FlightDraft(
                flightNumber = "JQ500",
                date = LocalDate.of(2026, 12, 18),
                from = Airports["SYD"],
                to = Airports["MEL"],
            ),
            uncertain = setOf(UncertainField.DepartureTime, UncertainField.ArrivalTime),
            uncertaintyKind = UncertaintyKind.TimeMissingCheck,
        )
        val state = initialReviewState(ImportSourceKind.BoardingPass, "today, 09:40", "M1...", listOf(incomplete))
        val action = state.resolveSubmit(now) as SubmitAction.NeedsCompletion
        assertEquals("bcbp-0", action.candidateId)
        assertEquals("JQ500", action.draft.flightNumber)
    }
}
