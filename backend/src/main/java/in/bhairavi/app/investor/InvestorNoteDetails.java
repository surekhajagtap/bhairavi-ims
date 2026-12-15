package in.bhairavi.app.investor;

/** What the investment note prints about the investor (INVT-06): names, address and the masked Aadhaar only. */
public record InvestorNoteDetails(String nameEn, String nameMr, String address, String aadhaarMasked) {
}
