-- =============================================================================================
-- V012: investment note PDF (INVT-06, 07; TRD 6.7). Note wording is editable by the Super Admin (note_template);
-- the proprietor printed in the header and signature line is in Firm settings (owner decision F, 9 Dec 2026).
-- Placeholders in {{double braces}} are filled in by the app; digits follow the note's English / Marathi choice.
-- Wording below follows the client's samples (MOIN027/2025 monthly, 06/10/2025 fixed term).
-- =============================================================================================
ALTER TABLE firm_settings ADD COLUMN proprietor_name varchar(120);
ALTER TABLE firm_settings ADD COLUMN proprietor_name_mr varchar(120);
ALTER TABLE firm_settings ADD COLUMN proprietor_mobile varchar(15);

CREATE TABLE note_template (
    template_key  varchar(40)  NOT NULL,
    language      varchar(2)   NOT NULL,
    body          text         NOT NULL,
    hint          varchar(300),            -- what the placeholders mean, shown on the Settings screen
    updated_at    timestamptz  NOT NULL DEFAULT now(),
    updated_by    uuid,
    PRIMARY KEY (template_key, language),
    CONSTRAINT note_template_lang_chk CHECK (language IN ('en', 'mr'))
);

INSERT INTO note_template (template_key, language, body, hint) VALUES
 ('TAGLINE', 'en', 'Way to Grow Your Wealth …', 'Line under the firm name'),
 ('FOOTER', 'en', 'THINK EQUITY !     THINK BHAIRAVI INVESTORS!!', 'Bottom line of the page (decision G)'),
 ('INVEST_LINE', 'mr', 'दिनांक {{investDate}} रोजी {{investorMr}} यांनी {{amount}}/-({{amountWordsMr}}) गुंतवले.',
  '{{investDate}} date, {{investorMr}} investor name, {{amount}} amount, {{amountWordsMr}} amount in Marathi words'),
 ('MONTHLY_RETURN', 'mr', 'दर मासिक व्याज {{rate}}% प्रमाणे {{payout}}/- रुपये({{payoutShortMr}}) मिळतील.',
  '{{rate}} rate, {{payout}} monthly return, {{payoutShortMr}} in words without रुपये मात्र (signed sample MOIN027/2025)'),
 ('MONTHLY_PERIOD_OPEN', 'mr', 'कालावधी : सदर गुंतवणूक ही फिक्स वेळेसाठी नसेल परंतु गुंतवणूक काढण्याआधी {{noticeMr}} आधी कळविणे बंधनकारक असेल.',
  'No fixed end. {{noticeMr}} notice period from the notice days, e.g. 30 = एक महिना'),
 ('MONTHLY_PERIOD_FIXED', 'mr', 'कालावधी : सदर गुंतवणूक {{tenureMr}} साठी असेल. मुद्दल {{amount}}/- दिनांक {{maturityDate}} रोजी परत मिळेल.',
  'Fixed months. {{tenureMr}} period, {{maturityDate}} date the principal is returned'),
 ('MONTHLY_PAYMENT', 'mr', 'परतावा : दरमहा दि. {{payoutDay2}} रोजी {{payoutModeMr}} पाठविण्यात येईल.',
  '{{payoutDay2}} payout day as two digits (06), {{payoutModeMr}} how it is paid, e.g. फोन पे वर'),
 ('FIXED_PERIOD', 'mr', 'कालावधी : सदर गुंतवणूक ही {{tenureMr}} फिक्स गुंतवणूक असेल.',
  '{{tenureMr}} period, e.g. साडेतीन वर्षे (42 महिने)'),
 ('FIXED_RETURN', 'mr', 'परतावा : {{amount}}/-({{amountShortMr}} मुद्दल)+ {{profit}}/-({{profitShortMr}} नफा) असे एकूण {{maturity}}/- {{maturityShortMr}} रुपये दिनांक {{maturityDate}} रोजी दिलेल्या चेक द्वारे मिळतील.',
  '{{amount}} principal, {{profit}} profit, {{maturity}} total on {{maturityDate}}; *ShortMr = in words'),
 ('SIGN_TAKER', 'mr', 'लिहून घेणार', 'Investor side of the signatures'),
 ('SIGN_GIVER', 'mr', 'लिहून देणार', 'Firm side of the signatures');
