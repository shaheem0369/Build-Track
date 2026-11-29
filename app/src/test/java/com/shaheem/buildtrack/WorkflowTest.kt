package com.shaheem.buildtrack

import com.shaheem.buildtrack.domain.*
import org.junit.Assert.*
import org.junit.Test

class WorkflowTest {
    @Test fun dashboardLabelAndBooleanFlagCannotGrantManagerRole() {
        assertEquals(UserRole.SITE_ENGINEER,Workflow.role(mapOf("displayName" to "Head Office Manager", "HEAD_OFFICE_MANAGER" to true)))
        assertEquals(UserRole.SITE_ENGINEER,Workflow.role(mapOf("role" to "head_office_manager")))
        assertEquals(UserRole.HEAD_OFFICE_MANAGER,Workflow.role(mapOf("role" to "HEAD_OFFICE_MANAGER")))
    }
    @Test fun noClaimMeansBasicEngineer() { assertEquals(UserRole.SITE_ENGINEER, Workflow.role(emptyMap())); assertEquals(UserRole.SITE_ENGINEER, Workflow.role(mapOf("admin" to true))) }
    @Test fun explicitRoleClaimMapsCorrectly() { assertEquals(UserRole.SITE_SUPERVISOR, Workflow.role(mapOf("role" to "SITE_SUPERVISOR"))) }
    @Test fun engineersCannotAssignOrVerify() {
        assertFalse(Workflow.canTransition(UserRole.SITE_ENGINEER, DefectStatus.PENDING, DefectStatus.ASSIGNED, true, true))
        assertFalse(Workflow.canTransition(UserRole.SITE_ENGINEER, DefectStatus.READY_FOR_INSPECTION, DefectStatus.RESOLVED, true, true))
    }
    @Test fun managerCannotSkipIndependentInspection() { assertFalse(Workflow.canTransition(UserRole.HEAD_OFFICE_MANAGER, DefectStatus.IN_PROGRESS, DefectStatus.RESOLVED, true, true)) }
    @Test fun evidenceAndAssignmentRequiredForRepairSubmission() {
        assertFalse(Workflow.canTransition(UserRole.SITE_ENGINEER, DefectStatus.IN_PROGRESS, DefectStatus.READY_FOR_INSPECTION, false, true))
        assertFalse(Workflow.canTransition(UserRole.SITE_ENGINEER, DefectStatus.IN_PROGRESS, DefectStatus.READY_FOR_INSPECTION, true, false))
        assertTrue(Workflow.canTransition(UserRole.SITE_ENGINEER, DefectStatus.IN_PROGRESS, DefectStatus.READY_FOR_INSPECTION, true, true))
    }
    @Test fun supervisorCanApproveOrRequestReworkOnlyAtInspection() {
        assertTrue(Workflow.canTransition(UserRole.SITE_SUPERVISOR, DefectStatus.READY_FOR_INSPECTION, DefectStatus.RESOLVED, false, true))
        assertTrue(Workflow.canTransition(UserRole.SITE_SUPERVISOR, DefectStatus.READY_FOR_INSPECTION, DefectStatus.IN_PROGRESS, false, true))
        assertFalse(Workflow.canTransition(UserRole.SITE_SUPERVISOR, DefectStatus.PENDING, DefectStatus.RESOLVED, false, true))
    }
}
