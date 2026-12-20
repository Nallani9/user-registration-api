package com.nallani.login.registration.model;

import org.springframework.http.HttpStatus;

public enum DeveloperMessages {
    INVALID_KEY("100","", HttpStatus.BAD_REQUEST),
    INVALID_HEADERS("","",HttpStatus.BAD_REQUEST),
    SYSTEM_ERROR("","",HttpStatus.BAD_REQUEST);

    private String messageId;
    private String msgkey;
    private HttpStatus httpsStatus;

    DeveloperMessages(String messageId, String msgkey, HttpStatus httpsStatus) {
        this.messageId = messageId;
        this.msgkey = msgkey;
        this.httpsStatus = httpsStatus;
    }

    public String getMessageId() {
        return messageId;
    }

    public String getMsgkey() {
        return msgkey;
    }

    public HttpStatus getHttpsStatus() {
        return httpsStatus;
    }
}
