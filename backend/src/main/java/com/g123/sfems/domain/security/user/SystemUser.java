package com.g123.sfems.domain.security.user;

import jakarta.persistence.Column;
import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;
import jakarta.persistence.PrimaryKeyJoinColumn;
import jakarta.persistence.Table;
import java.util.Arrays;
import java.util.List;

/**
 * Tài khoản quản trị hệ thống ({@link UserType#SYSTEM}), bảng con {@code user_systems}, không gắn đơn vị.
 * Chỉ quản trị cấp cao ({@code is_super_admin}) quản lý được tài khoản quản trị khác.
 * {@code allowed_ips} giới hạn thêm IP của riêng người này, ngoài {@code app.portal.admin-allowed-ips}.
 */
@Entity
@Table(name = "user_systems")
@DiscriminatorValue("SYSTEM")
@PrimaryKeyJoinColumn(name = "id")
public class SystemUser extends User {

    @Column(name = "is_super_admin", nullable = false)
    private boolean superAdmin;

    /** IP hoặc dải CIDR được đăng nhập, cách nhau dấu phẩy. Rỗng là theo danh sách chung. */
    @Column(name = "allowed_ips", length = 1000)
    private String allowedIps;

    @Column(name = "job_title", length = 255)
    private String jobTitle;

    @Column(length = 500)
    private String note;

    protected SystemUser() {
        // for JPA
    }

    public SystemUser(String username, String email, String passwordHash, String fullName, UserStatus status) {
        super(username, email, passwordHash, fullName, status);
    }

    @Override
    public UserType getUserType() {
        return UserType.SYSTEM;
    }

    /** Danh sách IP riêng đã tách, rỗng là không giới hạn thêm. */
    public List<String> allowedIpList() {
        if (allowedIps == null || allowedIps.isBlank()) {
            return List.of();
        }
        return Arrays.stream(allowedIps.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
    }

    public boolean isSuperAdmin() {
        return superAdmin;
    }

    public void setSuperAdmin(boolean superAdmin) {
        this.superAdmin = superAdmin;
    }

    public String getAllowedIps() {
        return allowedIps;
    }

    public void setAllowedIps(String allowedIps) {
        this.allowedIps = allowedIps;
    }

    public String getJobTitle() {
        return jobTitle;
    }

    public void setJobTitle(String jobTitle) {
        this.jobTitle = jobTitle;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }
}
