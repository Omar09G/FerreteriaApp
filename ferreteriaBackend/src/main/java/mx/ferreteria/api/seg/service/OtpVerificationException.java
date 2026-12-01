package mx.ferreteria.api.seg.service;

import mx.ferreteria.api.common.error.ValidacionException;
import mx.ferreteria.api.common.i18n.ErrorCode;

/** Permite confirmar el estado del desafío al responder un error OTP esperado. */
public final class OtpVerificationException extends ValidacionException {

    public OtpVerificationException(ErrorCode errorCode) {
        super(errorCode);
    }
}