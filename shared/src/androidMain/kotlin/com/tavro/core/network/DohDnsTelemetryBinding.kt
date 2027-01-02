// Expert CU round24 (sascio): entry/DI assembly PREP only. This file
// defines the one call the future wiring slice makes; nothing calls
// it, no entry install, no DI bind, no secret bind happens here.
// Compile UNVERIFIED; exact-head CI is the gate.
package com.tavro.core.network

/**
 * Caller-resolved assembly for the CQ [DohDns.bindTelemetry] seam,
 * restoring :core parity: :core DohDns always installed
 * `BandwidthEstimator.Default.eventListener` on sharedBaseClient and
 * `VaultCallTelemetry.interceptor` on sharedBaseClient +
 * createOkHttpClient (the interceptor self-gates on
 * [VaultCallTelemetry.enabled], default false, so installing it is
 * zero-overhead in release exactly as in :core).
 *
 * Wiring-slice contract (held, lead/entry call): invoke this BEFORE
 * first access to DohDns.sharedBaseClient / metadataClient, because
 * sharedBaseClient is lazy and freezes whatever is bound at first
 * access; createOkHttpClient reads the interceptor per call. Until
 * a caller does that, shared DohDns clients carry no telemetry —
 * the documented CQ divergence, unchanged by this prep.
 */
fun bindDohDnsTelemetry() {
    DohDns.bindTelemetry(
        BandwidthEstimator.Default.eventListener,
        VaultCallTelemetry.interceptor,
    )
}
