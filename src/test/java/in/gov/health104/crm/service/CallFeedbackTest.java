package in.gov.health104.crm.service;

import in.gov.health104.crm.config.ApiException;
import in.gov.health104.crm.domain.CallRecord;
import in.gov.health104.crm.integration.TelecomGateway;
import in.gov.health104.crm.repository.*;
import in.gov.health104.crm.web.dto.CallDtos.CallFeedbackRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CallFeedbackTest {

    @Mock private CallerRepository callers;
    @Mock private CallRecordRepository calls;
    @Mock private PatientRepository patients;
    @Mock private AppUserRepository users;
    @Mock private GrievanceService grievances;
    @Mock private TelecomGateway telecom;
    @Mock private AuditService audit;
    @InjectMocks private CallService service;

    @Test
    void savesUnansweredOutcomeAndClosesAttempt() {
        CallRecord call = new CallRecord();
        call.setCallRef("2026112600001");
        when(calls.findById(1L)).thenReturn(Optional.of(call));
        when(calls.save(any(CallRecord.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.saveFeedback(1L, new CallFeedbackRequest("NO_ANSWER", "No response"));

        assertEquals("NO_ANSWER", call.getFeedbackOutcome());
        assertEquals("No response", call.getFeedbackNotes());
        assertEquals("CLOSED", call.getStatus());
        assertNotNull(call.getFeedbackAt());
        assertNotNull(call.getClosedAt());
        verify(audit).record("CALL_FEEDBACK", "Call", call.getCallRef(), java.util.Map.of("outcome", "NO_ANSWER"));
    }

    @Test
    void answeredFeedbackDoesNotCloseTheCallWorkflow() {
        CallRecord call = new CallRecord();
        call.setCallRef("2026112600002");
        when(calls.findById(2L)).thenReturn(Optional.of(call));
        when(calls.save(any(CallRecord.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.saveFeedback(2L, new CallFeedbackRequest("ANSWERED", "Provided guidance"));

        assertEquals("ANSWERED", call.getFeedbackOutcome());
        assertEquals("OPEN", call.getStatus());
        assertNotNull(call.getFeedbackAt());
    }

    @Test
    void answeredFeedbackWithoutNotesIsRefused() {
        CallRecord call = new CallRecord();
        when(calls.findById(3L)).thenReturn(Optional.of(call));

        assertThrows(ApiException.class, () -> service.saveFeedback(3L, new CallFeedbackRequest("ANSWERED", "  ")));

        assertNull(call.getFeedbackAt());
        verify(calls, never()).save(any(CallRecord.class));
    }
}
