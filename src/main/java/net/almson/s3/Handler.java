package net.almson.s3;

import java.time.Instant;
import lombok.RequiredArgsConstructor;
import static net.almson.util.CollectionUtils.getLast;
import net.almson.util.Time;
import software.amazon.awssdk.http.apache.ApacheHttpClient;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;

@RequiredArgsConstructor
public class Handler {
    
    private static final S3Client CLIENT 
            = S3Client.builder()
                .httpClientBuilder(ApacheHttpClient.builder())
                .build();
    
    final String bucket;
//    final String prefix = "";

    public void sendRequest() {
        int objects = 0;
        long bytes = 0;

        int coreObjects = 0;
        int otherObjects = 0;
        long coreBytes = 0;
        long otherBytes = 0;

        Time start = Time.now();
        var response = CLIENT.listObjectsV2Paginator
                (ListObjectsV2Request.builder()
                    .bucket(bucket).build());
        for (var listing : response)
        {   
            for (var objectSummary : listing.contents()) {

                objects ++;
                bytes += objectSummary.size();

                String key = objectSummary.key();
                long size = objectSummary.size();

                if (key .endsWith ("media") || key .endsWith ("text")) {
                    coreObjects++;
                    coreBytes += size;
                }else {
                    otherObjects++;
                    otherBytes += size;
                }
            }

            String lastKey = getLast(listing.contents()).key();
            Instant lastDate = getLast(listing.contents()).lastModified();

            System.out.printf 
                    (lastKey.substring(0, 6) + " " + lastDate 
                        + "   %,d objects  %,d MB | Filtered %,d objects  %,d MB | Media+Text %,d objects  %,d MB | Other %,d objects  %,d MB\n"
                    , objects, bytes/1024/1024
                    , coreObjects+otherObjects, (coreBytes+otherBytes)/1024/1024
                    , coreObjects, coreBytes/1024/1024
                    , otherObjects, otherBytes/1024/1024);
        }

        System.out.printf ("Total: %,d objects  %,d MB | Filtered %,d objects  %,d MB | Media+Text %,d objects  %,d MB | Other %,d objects  %,d MB\n"
                    , objects, bytes/1024/1024
                    , coreObjects+otherObjects, (coreBytes+otherBytes)/1024/1024
                    , coreObjects, coreBytes/1024/1024
                    , otherObjects, otherBytes/1024/1024);
        System.out.printf ("Took " + (Time.now().minus(start)));
    }
}
