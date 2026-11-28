package org.example.filestorage;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.time.Instant;
import java.util.List;

import com.azure.storage.file.share.ShareClient;
import com.azure.storage.file.share.ShareFileClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;
import jakarta.servlet.http.HttpSession;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
class WebController {
    private static final Logger log = LoggerFactory.getLogger(WebController.class);
    private final AzureFiles files;

    WebController(AzureFiles files) { this.files = files; }

    @GetMapping("/login")
    String login() { return "login"; }

    @GetMapping("/")
    String dashboard(Model model, Principal principal) {
        model.addAttribute("username", principal.getName());
        model.addAttribute("account", files.account());
        model.addAttribute("share", files.shareName());
        try {
            ShareClient share = files.share();
            model.addAttribute("quota", share.getProperties().getQuota());
            model.addAttribute("used", share.getStatistics().getShareUsageInBytes());
        } catch (RuntimeException e) {
            log.error("Failed to retrieve Azure Files share statistics", e);
            model.addAttribute("storageError", "Storage information unavailable. Check configuration, identity and Azure permissions; see server logs.");
        }

        return "dashboard";
    }

    @org.springframework.web.bind.annotation.ModelAttribute("deadlineMillis")
    long deadlineMillis(HttpSession session) {
        Object loginTime = session.getAttribute(SecurityConfig.class.getName() + ".loginTime");
        return loginTime instanceof Instant instant ? instant.plusSeconds(900).toEpochMilli() : 0;
    }

    @PostMapping("/activity")
    @ResponseBody
    ResponseEntity<Void> activity() {
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/files")
    String browse(@RequestParam(defaultValue = "") String path,
                  @RequestParam(defaultValue = "") String q, Model model) {
        model.addAttribute("path", path);
        model.addAttribute("q", q);
        try {
            model.addAttribute("items", files.list(path, q));
        } catch (RuntimeException e) {
            log.error("Failed to list Azure Files directory", e);
            model.addAttribute("storageError", "Unable to list files. Check the directory and Azure configuration; see server logs.");
        }
        return "files";
    }

    @PostMapping("/upload")
    String upload(@RequestParam(defaultValue = "") String path, @RequestParam("files") List<MultipartFile> uploads,
                  RedirectAttributes redirect) {
        int completed = 0;
        try {
            AzureFiles.validPath(path);
            if (uploads.isEmpty() || uploads.stream().anyMatch(f -> f.getOriginalFilename() == null || f.getOriginalFilename().isBlank())) {
                throw new IllegalArgumentException("Select at least one file");
            }
            for (MultipartFile file : uploads) {
                files.upload(path, file);
                completed++;
            }
            redirect.addFlashAttribute("notice", completed + " file(s) uploaded.");
        } catch (IOException | RuntimeException e) {
            log.error("Upload failed after {} completed files", completed, e);
            redirect.addFlashAttribute("error", "Upload failed after " + completed + " file(s) completed. Check server logs.");
        }
        redirect.addAttribute("path", path);
        return "redirect:/files";
    }

    @GetMapping("/download")
    ResponseEntity<StreamingResponseBody> download(@RequestParam(defaultValue = "") String path,
                                                   @RequestParam String name) {
        ShareFileClient file = files.file(path, name);
        long length = file.getProperties().getContentLength();
        StreamingResponseBody body = output -> file.download(output);
        return ResponseEntity.ok().contentLength(length).contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(name, StandardCharsets.UTF_8).build().toString())
                .header("X-Content-Type-Options", "nosniff").body(body);
    }
}
