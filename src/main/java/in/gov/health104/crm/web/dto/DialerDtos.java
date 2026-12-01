package in.gov.health104.crm.web.dto;

public final class DialerDtos {
    private DialerDtos() {}

    /**
     * Softphone login for the signed-in user. wsUrl and domain are optional (null values are left out
     * of the JSON); when missing, the frontend uses VITE_SIP_WS_URL / VITE_SIP_DOMAIN.
     */
    public record DialerCredentials(String extension, String password, String wsUrl, String domain) {}
}
