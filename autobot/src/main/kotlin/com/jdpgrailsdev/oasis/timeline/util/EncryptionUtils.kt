/*
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements.  See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership.  The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License.  You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */

package com.jdpgrailsdev.oasis.timeline.util

import com.jdpgrailsdev.oasis.timeline.exception.SecurityException
import org.springframework.beans.factory.InitializingBean
import java.nio.charset.Charset
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

private const val GCM_TRANSFORMATION = "AES/GCM/NoPadding"
private const val GCM_PREFIX = "gcm1:"
private const val GCM_NONCE_SIZE = 12
private const val GCM_TAG_BITS = 128

/** Collection of utility methods that support the encryption and decryption of string values. */
class EncryptionUtils(
  private val key: String,
  private val transformation: String,
) : InitializingBean {
  private lateinit var keySpec: SecretKeySpec
  private val random = SecureRandom()

  @Throws(Exception::class)
  override fun afterPropertiesSet() {
    keySpec = SecretKeySpec(key.toByteArray(Charset.defaultCharset()), "AES")
    Cipher.getInstance(transformation)
    Cipher.getInstance(GCM_TRANSFORMATION)
  }

  /**
   * Encrypts the provided value.
   *
   * @param value The value to be encrypted.
   * @return The encrypted value.
   * @throws SecurityException if unable to perform the encryption.
   */
  @Throws(SecurityException::class)
  fun encrypt(value: String): String {
    try {
      val nonce = ByteArray(GCM_NONCE_SIZE).also(random::nextBytes)
      val cipher = Cipher.getInstance(GCM_TRANSFORMATION)
      cipher.init(Cipher.ENCRYPT_MODE, keySpec, GCMParameterSpec(GCM_TAG_BITS, nonce))
      val encrypted = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
      return GCM_PREFIX + Base64.getEncoder().encodeToString(nonce + encrypted)
    } catch (e: GeneralSecurityException) {
      throw SecurityException("Unable to encrypt value", e)
    }
  }

  /**
   * Decrypts the provided value.
   *
   * @param value The value to be decrypted.
   * @return The decrypted value.
   * @throws SecurityException if unable to perform the decryption.
   */
  @Throws(SecurityException::class)
  fun decrypt(value: String?): String {
    try {
      requireNotNull(value)
      return if (value.startsWith(GCM_PREFIX)) {
        val encoded = Base64.getDecoder().decode(value.removePrefix(GCM_PREFIX))
        require(encoded.size >= GCM_NONCE_SIZE + GCM_TAG_BITS / 8)
        val cipher = Cipher.getInstance(GCM_TRANSFORMATION)
        cipher.init(
          Cipher.DECRYPT_MODE,
          keySpec,
          GCMParameterSpec(GCM_TAG_BITS, encoded, 0, GCM_NONCE_SIZE),
        )
        String(
          cipher.doFinal(encoded, GCM_NONCE_SIZE, encoded.size - GCM_NONCE_SIZE),
          Charsets.UTF_8,
        )
      } else {
        val cipher = Cipher.getInstance(transformation)
        cipher.init(Cipher.DECRYPT_MODE, keySpec)
        String(cipher.doFinal(Base64.getDecoder().decode(value)), Charset.defaultCharset())
      }
    } catch (e: GeneralSecurityException) {
      throw SecurityException("Unable to decrypt value", e)
    } catch (e: IllegalArgumentException) {
      throw SecurityException("Unable to decrypt value", e)
    }
  }
}
