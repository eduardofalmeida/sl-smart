package com.slsmart.whatsapp.service;

public interface WhatsAppGateway {

    WhatsAppSendResult send(String destination, String body);
}
