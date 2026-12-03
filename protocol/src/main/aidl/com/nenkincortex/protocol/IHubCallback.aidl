package com.nenkincortex.protocol;
oneway interface IHubCallback {
    void onResult(long requestId, String code, String json);
}

