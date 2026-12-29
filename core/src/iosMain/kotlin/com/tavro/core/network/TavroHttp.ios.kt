package com.tavro.core.network

import io.ktor.client.HttpClient
import io.ktor.client.engine.darwin.Darwin

/**
 * iOS: Ktor on the Darwin engine (NSURLSession).
 *
 * Accepted feature loss vs Android: NSURLSession always uses the system
 * resolver, so the custom DNS/DoH (sinkhole bypass, IPv4-first) cannot run
 * here. Header order/casing and Accept-Encoding are also engine-managed.
 * Behaviour above the engine (timeouts, redirects, status handling) is the
 * shared configuration in commonMain.
 */
actual fun createTavroHttpClient(profile: TavroHttpProfile): HttpClient =
    HttpClient(Darwin).configured(profile)
