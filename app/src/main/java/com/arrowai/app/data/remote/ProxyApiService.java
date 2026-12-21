package com.arrowai.app.data.remote;

import com.arrowai.app.data.remote.dto.GroqModelsResponse;
import com.arrowai.app.data.remote.dto.HealthResponse;

import retrofit2.Call;
import retrofit2.http.GET;

/**
 * Retrofit contract for backend proxy health and live Groq model discovery.
 */
public interface ProxyApiService {

    @GET("health")
    Call<HealthResponse> checkHealth();

    @GET("api/v1/models")
    Call<GroqModelsResponse> listModels();
}
