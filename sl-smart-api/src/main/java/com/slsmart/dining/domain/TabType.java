package com.slsmart.dining.domain;

public enum TabType {
    TABLE,
    STANDALONE,
    NOMINAL,
    QR_CODE,
    ID_CARD,
    DELIVERY,
    /** Aberta pelo totem (D-129): sem mesa nem garçom; paga no caixa. */
    KIOSK
}
