package com.shaheem.buildtrack

import com.shaheem.buildtrack.domain.*
import org.junit.Assert.*
import org.junit.Test

class ProjectManagementTest {
    private fun project() = ProjectInput("Kandy apartment project","Construction quality monitoring.","Kandy, Sri Lanka","Tower A",7.29,80.63,1000,2000)
    @Test fun acceptsRealProjectInput() { assertNull(project().error()) }
    @Test fun rejectsMissingNameAndAddress() { assertNotNull(project().copy(name="").error()); assertNotNull(project().copy(address="").error()) }
    @Test fun rejectsInvalidCoordinates() { assertNotNull(project().copy(latitude=Double.NaN).error()); assertNotNull(project().copy(longitude=181.0).error()) }
    @Test fun rejectsReversedProjectDates() { assertNotNull(project().copy(expectedCompletionDate=999).error()) }
    @Test fun onlySupportedStatusesAccepted() { assertNotNull(project().copy(status="DELETED").error()); assertNull(project().copy(status="ARCHIVED").error()) }
    @Test fun deadlinesUseInstantAndDoNotChangeDefectStatus() {
        assertEquals(DeadlineState.WITHIN_DEADLINE,Deadlines.state(200_000_000,"ASSIGNED",1000))
        assertEquals(DeadlineState.APPROACHING,Deadlines.state(80_000_000,"IN_PROGRESS",1000))
        assertEquals(DeadlineState.OVERDUE,Deadlines.state(1000,"READY_FOR_INSPECTION",2000))
        assertEquals(DeadlineState.CLOSED,Deadlines.state(1000,"RESOLVED",2000))
        assertEquals(DeadlineState.NOT_SET,Deadlines.state(0,"PENDING",2000))
    }
    @Test fun assignedSupervisorCanRepairButUnassignedSupervisorCannot() {
        assertTrue(Workflow.canRepair(UserRole.SITE_SUPERVISOR,"supervisor-a","supervisor-a"))
        assertFalse(Workflow.canRepair(UserRole.SITE_SUPERVISOR,"supervisor-b","supervisor-a"))
    }
    @Test fun repairerCannotApproveOwnWork() {
        assertFalse(Workflow.canInspect(UserRole.SITE_SUPERVISOR,"supervisor-a","supervisor-a"))
        assertTrue(Workflow.canInspect(UserRole.SITE_SUPERVISOR,"supervisor-b","supervisor-a"))
        assertFalse(Workflow.canInspect(UserRole.SITE_ENGINEER,"engineer","supervisor-a"))
        assertFalse(Workflow.canInspect(UserRole.SITE_SUPERVISOR,"supervisor-b",""))
    }
}
