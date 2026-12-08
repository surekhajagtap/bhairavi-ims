package in.bhairavi.app.cheque;

import java.util.UUID;

/** A cheque leaf as other modules see it: "SBI · XXXXXX1234 · cheque 006281". */
public record ChequeRef(UUID id, String chequeNo, String status, UUID bankAccountId, String bankLabel) {
}
