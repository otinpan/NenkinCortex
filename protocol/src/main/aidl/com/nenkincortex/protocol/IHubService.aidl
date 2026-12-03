package com.nenkincortex.protocol;
import com.nenkincortex.protocol.IHubCallback;
interface IHubService {
    // Synchronous admission/security check only; results arrive asynchronously.
    void request(int protocolVersion, long requestId, String operation, IHubCallback callback);
    void disconnect(IHubCallback callback);
}

