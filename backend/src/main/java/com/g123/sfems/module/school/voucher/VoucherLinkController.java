package com.g123.sfems.module.school.voucher;

import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** API phiếu liên quan {@code /api/voucher_links} ({@link VoucherLinks}). Ai đọc được phiếu thì đọc được. */
@RestController
@RequestMapping("/api/voucher_links")
public class VoucherLinkController {

    private final VoucherLinks links;

    public VoucherLinkController(VoucherLinks links) {
        this.links = links;
    }

    @GetMapping
    public List<VoucherLinks.Link> list(@RequestParam String resource, @RequestParam Long id) {
        return links.of(resource, id);
    }
}
