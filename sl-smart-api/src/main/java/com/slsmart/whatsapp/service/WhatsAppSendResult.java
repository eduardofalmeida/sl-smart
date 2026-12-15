package com.slsmart.whatsapp.service;

public record WhatsAppSendResult(boolean sent, String provider, String fallbackUrl, String error) {
}
