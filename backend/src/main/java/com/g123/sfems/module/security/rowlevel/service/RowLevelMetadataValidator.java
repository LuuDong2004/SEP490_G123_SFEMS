package com.g123.sfems.module.security.rowlevel.service;

import com.g123.sfems.shared.security.rowlevel.FieldDescriptor;
import jakarta.persistence.EntityManager;
import jakarta.persistence.metamodel.Attribute;
import jakarta.persistence.metamodel.EntityType;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Đối chiếu phần khai trong mã nguồn (cột, liên kết) với mô hình JPA khi khởi động, sai thì không cho chạy.
 * Chính sách trong CSDL hỏng thì xử lý khác: chỉ tắt riêng nó, xem {@link RowLevelPolicyCache}.
 */
@Component
public class RowLevelMetadataValidator {

    private static final Logger log = LoggerFactory.getLogger(RowLevelMetadataValidator.class);

    private final RowLevelRegistry registry;
    private final EntityManager entityManager;

    public RowLevelMetadataValidator(RowLevelRegistry registry, EntityManager entityManager) {
        this.registry = registry;
        this.entityManager = entityManager;
    }

    /** Chạy khi ứng dụng sẵn sàng vì cần mô hình JPA. Trùng tên resource hay khoá đã bị {@link RowLevelRegistry} chặn trước đó. */
    @EventListener(ApplicationReadyEvent.class)
    public void validate() {
        List<String> problems = new ArrayList<>();

        for (RowLevelRegistry.Managed managed : registry.all()) {
            EntityType<?> entity = entityManager.getMetamodel().entity(managed.entityClass());

            for (FieldDescriptor field : managed.fields().values()) {
                Attribute<?, ?> attribute;
                try {
                    attribute = entity.getAttribute(field.attribute());
                } catch (IllegalArgumentException e) {
                    problems.add("%s: field \"%s\" does not exist on %s".formatted(
                            managed.resource(), field.attribute(), managed.entityClass().getSimpleName()));
                    continue;
                }

                boolean association = attribute.isAssociation();
                if (association != (field.kind() == FieldDescriptor.Kind.REFERENCE)) {
                    // Loại cột quyết định sinh EXISTS hay so trực tiếp, khai sai thì câu SQL không chạy được.
                    problems.add("%s: field \"%s\" is declared %s but is %san association".formatted(
                            managed.resource(), field.attribute(), field.kind(), association ? "" : "not "));
                }
            }

            for (String unsafe : managed.policySet().notCheckSafe()) {
                boolean declared = managed.fields().values().stream()
                        .anyMatch(field -> field.attribute().equals(unsafe));
                if (!declared) {
                    // Chỉ ghi log: kê thừa một cột không dùng trong chính sách thì vô hại.
                    log.debug("{}: notCheckSafe names \"{}\", which is not a declared policy field",
                            managed.resource(), unsafe);
                }
            }
        }

        if (!problems.isEmpty()) {
            throw new IllegalStateException(
                    "Row-level metadata does not match the entity model:\n  " + String.join("\n  ", problems));
        }

        log.info("Row-level security is managing {} resource(s): {}",
                registry.all().size(),
                registry.all().stream().map(RowLevelRegistry.Managed::resource).toList());
    }
}
