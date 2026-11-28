package org.example.filestorage;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.io.IOException;

import com.azure.storage.file.share.ShareFileClient;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

class AzureFilesTest {
    @Test
    void uploadsMultipleRangesAndCreatesExactLength() throws Exception {
        AzureFiles service = spy(new AzureFiles("account", "share", ""));
        ShareFileClient client = mock(ShareFileClient.class);
        doReturn(client).when(service).file(any(), any());
        byte[] content = new byte[4 * 1024 * 1024 + 42];
        service.upload("", new MockMultipartFile("files", "test.txt", "text/plain", content));
        verify(client).create(content.length);
        verify(client, times(2)).uploadRangeWithResponse(any(), any(), any());
    }

    @Test
    void removesPartialFileOnShortStream() throws Exception {
        AzureFiles service = spy(new AzureFiles("account", "share", ""));
        ShareFileClient client = mock(ShareFileClient.class);
        doReturn(client).when(service).file(any(), any());
        MultipartFile upload = mock(MultipartFile.class);
        when(upload.getOriginalFilename()).thenReturn("file.txt");
        when(upload.getSize()).thenReturn(10L);
        when(upload.getInputStream()).thenReturn(new ByteArrayInputStream(new byte[2]));
        org.junit.jupiter.api.Assertions.assertThrows(IOException.class, () -> service.upload("", upload));
        verify(client).create(anyLong());
        verify(client).delete();
    }
}
