package in.bhairavi.app.notification.application;

import java.nio.charset.StandardCharsets;

import jakarta.mail.internet.MimeMessage;

import in.bhairavi.app.settings.SettingsFacade;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

/**
 * Email alerts through the firm's SMTP account (MailHog in dev): a simple HTML email with a plain-text copy for mail
 * apps that do not show HTML. Layout and words: {@link AlertText}.
 */
@Component
class EmailSender implements ChannelSender {

    private final JavaMailSender mail;
    private final NotificationProperties props;
    private final SettingsFacade settings;

    EmailSender(JavaMailSender mail, NotificationProperties props, SettingsFacade settings) {
        this.mail = mail;
        this.props = props;
        this.settings = settings;
    }

    @Override
    public NotificationService.Channel channel() {
        return NotificationService.Channel.EMAIL;
    }

    @Override
    public Result send(Message m) throws Exception {
        if (m.email() == null || m.email().isBlank()) {
            return Result.SKIPPED;
        }
        AlertText.Email email = AlertText.email(m.alert(), m.name(), settings.firm().name(), props.webBaseUrl());
        MimeMessage message = mail.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(message, true, StandardCharsets.UTF_8.name());
        helper.setFrom(props.mailFrom());
        helper.setTo(m.email());
        helper.setSubject(email.subject());
        helper.setText(email.text(), email.html());
        mail.send(message);
        return Result.SENT;
    }
}
