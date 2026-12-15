package in.bhairavi.app.settings;

import java.util.UUID;

/** Firm details printed on notes and documents. */
public record FirmProfile(String name, String address, String phone, String registrationNo, UUID logoFileId,
        UUID stampFileId, UUID signatureFileId, String proprietorName, String proprietorNameMr, String proprietorMobile) {
}
