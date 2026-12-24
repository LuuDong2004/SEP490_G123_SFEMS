package com.g123.sfems.domain.school.inventory;

import com.g123.sfems.domain.school.facility.Room;
import com.g123.sfems.domain.school.voucher.ApprovalFlowType;
import com.g123.sfems.domain.school.voucher.ApprovalStep;
import com.g123.sfems.domain.school.voucher.SchoolVoucher;
import com.g123.sfems.shared.security.rowlevel.RowLevelResource;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.hibernate.annotations.BatchSize;

/**
 * Phiếu kiểm kê của một trường, cũng là biên bản kiểm kê. Lúc lập, phiếu chụp sổ thiết bị thành các dòng.
 * Duyệt thì ghi kết quả vào sổ: thiếu thành Mất, tình trạng và phòng theo thực tế.
 * Thiết bị thừa sinh một phiếu ghi tăng nháp, phiếu đó duyệt như bình thường.
 */
@RowLevelResource("inventory_sessions")
@Entity
@Table(name = "inventory_sessions")
public class InventorySession extends SchoolVoucher {

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "campaign_id")
    private InventoryCampaign campaign;

    @Column(nullable = false, length = 255)
    private String title;

    @Column(name = "inventory_date", nullable = false)
    private LocalDate inventoryDate;

    /** Kiểm kê một phòng, trống là cả trường hoặc cả cơ sở. */
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "room_id")
    private Room room;

    /** Kiểm kê toàn một cơ sở, có khi người lập bị giới hạn trong cơ sở đó. Trống cả phòng lẫn cơ sở là cả trường. */
    @Column(name = "campus_id")
    private Long campusId;

    /** Thành phần tổ kiểm kê. */
    @Column(length = 1000)
    private String council;

    @Column(length = 2000)
    private String conclusion;

    /** Họ tên người kết luận, thường là chủ tịch hội đồng hoặc tổ trưởng tổ kiểm kê. */
    @Column(name = "concluded_by", length = 100)
    private String concludedBy;

    @OneToMany(mappedBy = "session", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @OrderBy("lineNo ASC")
    @BatchSize(size = 50)
    private List<InventoryLine> lines = new ArrayList<>();

    @OneToMany(mappedBy = "session", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @OrderBy("lineNo ASC")
    @BatchSize(size = 50)
    private List<InventorySurplus> surplus = new ArrayList<>();

    @Override
    public String numberPrefix() {
        return "KK";
    }

    @Override
    public LocalDate documentDate() {
        return inventoryDate;
    }

    @Override
    public List<ApprovalStep> approvalChain() {
        return ApprovalFlowType.INVENTORY_SESSIONS.defaultSteps();
    }

    public InventoryCampaign getCampaign() {
        return campaign;
    }

    public void setCampaign(InventoryCampaign campaign) {
        this.campaign = campaign;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public LocalDate getInventoryDate() {
        return inventoryDate;
    }

    public void setInventoryDate(LocalDate inventoryDate) {
        this.inventoryDate = inventoryDate;
    }

    public Long getCampusId() {
        return campusId;
    }

    public void setCampusId(Long campusId) {
        this.campusId = campusId;
    }

    public Room getRoom() {
        return room;
    }

    public void setRoom(Room room) {
        this.room = room;
    }

    public String getCouncil() {
        return council;
    }

    public void setCouncil(String council) {
        this.council = council;
    }

    public String getConclusion() {
        return conclusion;
    }

    public void setConclusion(String conclusion) {
        this.conclusion = conclusion;
    }

    public String getConcludedBy() {
        return concludedBy;
    }

    public void setConcludedBy(String concludedBy) {
        this.concludedBy = concludedBy;
    }

    public List<InventoryLine> getLines() {
        return lines;
    }

    public void replaceLines(List<InventoryLine> replacement) {
        lines.clear();
        for (InventoryLine line : replacement) {
            line.setSession(this);
            lines.add(line);
        }
    }

    public List<InventorySurplus> getSurplus() {
        return surplus;
    }

    public void replaceSurplus(List<InventorySurplus> replacement) {
        surplus.clear();
        for (InventorySurplus item : replacement) {
            item.setSession(this);
            surplus.add(item);
        }
    }
}
