package com.college.library.service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

import jakarta.annotation.PostConstruct;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

@Service
public class Msg91SmsService implements SmsService {

    private static final String MSG91_FLOW_API = "https://control.msg91.com/api/v5/flow/";
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd MMM yyyy");

    private final RestClient restClient;
    private final boolean enabled;
    private final String authKey;
    private final String flowId;
    private final String senderId;

    public Msg91SmsService(
            RestClient.Builder restClientBuilder,
            @Value("${library.reminders.sms.enabled:false}") boolean enabled,
            @Value("${library.reminders.sms.auth-key:}") String authKey,
            @Value("${library.reminders.sms.flow-id:}") String flowId,
            @Value("${library.reminders.sms.sender-id:}") String senderId
    ) {
        this.restClient = restClientBuilder.build();
        this.enabled = enabled;
        this.authKey = authKey;
        this.flowId = flowId;
        this.senderId = senderId;
    }

    @PostConstruct
    void validateConfiguration() {
        if (enabled && (authKey.isBlank() || flowId.isBlank() || senderId.isBlank())) {
            throw new IllegalStateException(
                    "MSG91 is enabled but MSG91_AUTH_KEY, MSG91_FLOW_ID, or MSG91_SENDER_ID is missing.");
        }
    }

    @Override
    public boolean isEnabled() {
        return enabled;
    }

    @Override
    public void sendBookReturnReminder(
            String mobileNumber,
            String memberName,
            String bookTitle,
            LocalDate dueDate
    ) {
        if (!enabled) {
            return;
        }

        String mobiles = formatIndianMobileNumber(mobileNumber);
        Map<String, Object> recipient = Map.of(
                "mobiles", mobiles,
                "VAR1", memberName,
                "VAR2", bookTitle,
                "VAR3", DATE_FORMAT.format(dueDate)
        );
        Map<String, Object> payload = Map.of(
                "template_id", flowId,
                "sender", senderId,
                "short_url", "0",
                "recipients", List.of(recipient)
        );

        restClient.post()
                .uri(MSG91_FLOW_API)
                .header("authkey", authKey)
                .body(payload)
                .retrieve()
                .toBodilessEntity();
    }

    private static String formatIndianMobileNumber(String mobileNumber) {
        if (mobileNumber == null) {
            throw new IllegalArgumentException("The member has no mobile number for the reminder.");
        }
        String digits = mobileNumber.replaceAll("\\D", "");
        if (digits.length() == 10) {
            return "91" + digits;
        }
        if (digits.length() == 12 && digits.startsWith("91")) {
            return digits;
        }
        throw new IllegalArgumentException("The member mobile number must be a valid Indian 10-digit number.");
    }
}
