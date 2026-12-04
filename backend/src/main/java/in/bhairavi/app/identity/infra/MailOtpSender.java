package in.bhairavi.app.identity.infra;

import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

@Component
class MailOtpSender implements OtpSender {

    private final JavaMailSender mail;
    private final IdentityProperties props;

    MailOtpSender(JavaMailSender mail, IdentityProperties props) {
        this.mail = mail;
        this.props = props;
    }

    @Override
    public void send(String email, String name, String code) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(props.mailFrom());
        message.setTo(email);
        message.setSubject("Bhairavi login code: " + code);
        message.setText("""
                Hello %s,

                Your login code is %s. It is valid for %d minutes.

                If you did not try to log in, tell the office head.
                """.formatted(name, code, props.otpTtl().toMinutes()));
        mail.send(message);
    }
}
