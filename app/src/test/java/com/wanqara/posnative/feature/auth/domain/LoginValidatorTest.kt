package com.wanqara.posnative.feature.auth.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LoginValidatorTest {
    @Test
    fun `same messages as the web yup schema`() {
        assertEquals(LoginValidator.MSG_EMAIL_REQUIRED, LoginValidator.validateEmail(""))
        assertEquals(LoginValidator.MSG_EMAIL_INVALID, LoginValidator.validateEmail("kevin@"))
        assertNull(LoginValidator.validateEmail("cajero@empresa.com"))
        assertEquals(LoginValidator.MSG_PASSWORD_REQUIRED, LoginValidator.validatePassword(""))
        assertEquals(LoginValidator.MSG_PASSWORD_MIN, LoginValidator.validatePassword("12345"))
        assertNull(LoginValidator.validatePassword("123456"))
    }

    @Test
    fun `tenant accepts a RUC or a subdomain`() {
        assertNull(LoginValidator.validateRuc("1792780241001"))
        assertNull(LoginValidator.validateRuc("comercios"))
        assertEquals(LoginValidator.MSG_RUC_INVALID, LoginValidator.validateRuc("17927802"))
        assertEquals(LoginValidator.MSG_RUC_REQUIRED, LoginValidator.validateRuc("  "))
        assertEquals(LoginValidator.MSG_DOMAIN_INVALID, LoginValidator.validateRuc("mi empresa"))
        assertTrue(LoginValidator.validate("", "", "").isValid.not())
    }
}
