package com.slsmart.customers.service;

/** Regra vigente da empresa: o programa pode estar desligado e cada ponto vale N reais. */
public record LoyaltyProgram(boolean enabled, int reaisPerPoint) {
}
