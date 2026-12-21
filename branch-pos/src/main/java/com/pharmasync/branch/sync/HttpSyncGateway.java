package com.pharmasync.branch.sync;

import com.pharmasync.branch.config.BranchProperties;
import com.pharmasync.branch.core.LinkDownException;
import com.pharmasync.common.sync.CentralUpdate;
import com.pharmasync.common.sync.CentralUpdateDto;
import com.pharmasync.common.sync.SyncAck;
import com.pharmasync.common.sync.SyncBatch;
import com.pharmasync.common.sync.SyncGateway;
import java.util.Arrays;
import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Adapter pattern: talks to head office over HTTP. Any failure is reported as a link-down,
 * so the sync client stops and the next run resumes from the last acknowledged operation.
 */
@Component
public class HttpSyncGateway implements SyncGateway {

    private final RestClient client;

    public HttpSyncGateway(BranchProperties properties) {
        this.client = RestClient.builder().baseUrl(properties.headOfficeUrl()).build();
    }

    @Override
    public SyncAck receive(SyncBatch batch) {
        try {
            SyncAck ack = client.post()
                    .uri("/api/v1/sync/operations")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(batch)
                    .retrieve()
                    .body(SyncAck.class);
            if (ack == null) {
                throw new LinkDownException("Head office sent an empty answer");
            }
            return ack;
        } catch (RestClientException e) {
            throw new LinkDownException("Head office unreachable: " + e.getMessage());
        }
    }

    @Override
    public List<CentralUpdate> updatesSince(long version) {
        try {
            CentralUpdateDto[] dtos = client.get()
                    .uri("/api/v1/sync/updates?since=" + version)
                    .retrieve()
                    .body(CentralUpdateDto[].class);
            if (dtos == null) {
                return List.of();
            }
            return Arrays.stream(dtos).map(CentralUpdateDto::toUpdate).toList();
        } catch (RestClientException e) {
            throw new LinkDownException("Head office unreachable: " + e.getMessage());
        }
    }
}
