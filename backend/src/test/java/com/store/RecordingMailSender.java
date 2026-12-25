package com.store;

import jakarta.mail.internet.MimeMessage;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.mail.javamail.JavaMailSenderImpl;

class RecordingMailSender extends JavaMailSenderImpl {

    final List<MimeMessage> sent = new CopyOnWriteArrayList<>();

    @Override
    protected void doSend(MimeMessage[] messages, Object[] originals) {
        sent.addAll(List.of(messages));
    }
}
