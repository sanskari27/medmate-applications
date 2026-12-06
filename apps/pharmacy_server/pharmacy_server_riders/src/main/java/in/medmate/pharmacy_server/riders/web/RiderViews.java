package in.medmate.pharmacy_server.riders.web;

import java.util.List;
import java.util.Map;

public final class RiderViews {

    private RiderViews() {}

    public record DocumentFlag(
            boolean aadhaar, boolean pan, boolean drivingLicence, boolean registrationCertificate, boolean insurance) {}

    public record PhotoView(String id, double latitude, double longitude, String url) {}

    public record ProfileResponse(
            String accountId,
            String phone,
            String partnerType,
            String name,
            String whatsappNumber,
            String email,
            String aadhaarNumber,
            String panNumber,
            String drivingLicenceNumber,
            String registrationCertificateNumber,
            DocumentFlag documents,
            List<PhotoView> photos,
            String verificationStatus,
            boolean online,
            String submittedAt,
            String reviewedAt,
            String reviewComment,
            String dateOfBirth,
            String emergencyPhone,
            String referralCode,
            boolean policeConsent,
            String payoutKind,
            String accountHolder,
            String accountNumber,
            String ifsc,
            String upiId,
            boolean payoutAccepted) {}

    public record PresenceResponse(boolean online, String verificationStatus) {}

    public record LocationResponse(int nextPingSeconds) {}

    public record RiderSummary(
            String accountId,
            String phone,
            String name,
            String partnerType,
            String verificationStatus,
            String submittedAt,
            long completedOrders) {}

    public record RiderList(List<RiderSummary> riders, int page, int size, long total) {}

    public record RiderDetail(
            String accountId,
            String phone,
            String partnerType,
            String name,
            String whatsappNumber,
            String email,
            String aadhaarNumber,
            String panNumber,
            String drivingLicenceNumber,
            String registrationCertificateNumber,
            Map<String, String> documents,
            List<PhotoView> photos,
            String verificationStatus,
            boolean online,
            String submittedAt,
            String reviewedAt,
            String reviewComment,
            String dateOfBirth,
            String emergencyPhone,
            String referralCode,
            boolean policeConsent,
            String payoutKind,
            String accountHolder,
            String accountNumber,
            String ifsc,
            String upiId,
            boolean payoutAccepted) {}

    public record ReviewResponse(String accountId, String verificationStatus, String reviewComment, boolean online) {}

    public record StoredFile(String contentType, byte[] body) {}

    public record DailyBonus(Integer orderCount, Integer bonusRupees) {}

    public record WorkRates(Integer perOrderRupees, Integer perKmRupees, List<DailyBonus> dailyBonuses) {}
}
