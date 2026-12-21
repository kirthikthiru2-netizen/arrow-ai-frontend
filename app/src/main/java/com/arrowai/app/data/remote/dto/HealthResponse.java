package com.arrowai.app.data.remote.dto;

import com.google.gson.annotations.SerializedName;

/**
 * Health check response from the ARROW AI backend proxy.
 */
public class HealthResponse {
    @SerializedName("ok")
    public boolean ok;

    @SerializedName("service")
    public String service;

    @SerializedName("groqConfigured")
    public boolean groqConfigured;

    @SerializedName("authRequired")
    public boolean authRequired;
}
