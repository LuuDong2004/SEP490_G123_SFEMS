package com.g123.sfems.module.security.rowlevel.service;

import com.g123.sfems.shared.security.rowlevel.FieldDescriptor;
import com.g123.sfems.shared.security.rowlevel.RowLevelContextProvider;
import com.g123.sfems.shared.security.rowlevel.RowLevelPolicySet;
import com.g123.sfems.shared.security.rowlevel.RowLevelResource;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import org.springframework.stereotype.Component;

/**
 * Danh sách resource chịu phạm vi dòng và những gì chính sách trên đó được khai. Dựng một lần từ các bean
 * {@link RowLevelPolicySet}, không đọc CSDL, không đổi sau khi khởi động.
 * Tên resource ở {@link RowLevelResource} trên entity phải khớp tên ở bộ chính sách, sai thì không khởi động được.
 * {@link RowLevelMetadataValidator} đối chiếu tiếp các cột với mô hình JPA.
 */
@Component
public class RowLevelRegistry {

    private final Map<String, Managed> byResource = new TreeMap<>();
    private final Map<Class<?>, Managed> byEntity = new LinkedHashMap<>();
    private final Map<String, RowLevelContextProvider> context = new TreeMap<>();

    public RowLevelRegistry(List<RowLevelPolicySet<?>> policySets,
                            List<RowLevelContextProvider> contextProviders) {

        for (RowLevelPolicySet<?> policySet : policySets) {
            Managed managed = Managed.of(policySet);

            Managed clash = byResource.putIfAbsent(managed.resource(), managed);
            if (clash != null) {
                throw new IllegalStateException(
                        "Two policy sets both claim the resource \"%s\": %s and %s".formatted(
                                managed.resource(),
                                clash.policySet().getClass().getName(),
                                policySet.getClass().getName()));
            }
            byEntity.put(managed.entityClass(), managed);
        }

        for (RowLevelContextProvider provider : contextProviders) {
            RowLevelContextProvider clash = context.putIfAbsent(provider.key(), provider);
            if (clash != null) {
                // Trùng khoá thì không biết bean nào trả lời, nên dừng luôn.
                throw new IllegalStateException(
                        "Two context providers both claim the key \"%s\": %s and %s".formatted(
                                provider.key(),
                                clash.getClass().getName(),
                                provider.getClass().getName()));
            }
        }
    }

    public Optional<Managed> byResource(String resource) {
        return Optional.ofNullable(byResource.get(resource));
    }

    /**
     * Resource của một entity, rỗng nếu không chịu phạm vi dòng. Phải dò lên lớp cha vì Hibernate trả về proxy là lớp con,
     * nếu không thì đối tượng nạp trễ sẽ bị coi là không giới hạn.
     */
    public Optional<Managed> byEntity(Class<?> entityClass) {
        for (Class<?> type = entityClass; type != null && type != Object.class; type = type.getSuperclass()) {
            Managed managed = byEntity.get(type);
            if (managed != null) {
                return Optional.of(managed);
            }
        }
        return Optional.empty();
    }

    public Collection<Managed> all() {
        return byResource.values();
    }

    public Optional<RowLevelContextProvider> contextProvider(String key) {
        return Optional.ofNullable(context.get(key));
    }

    public Collection<RowLevelContextProvider> contextProviders() {
        return context.values();
    }

    /** Một resource, kèm các cột tra theo tên dùng trong chính sách. */
    public record Managed(
            String resource,
            Class<?> entityClass,
            RowLevelPolicySet<?> policySet,
            Map<String, FieldDescriptor> fields) {

        static Managed of(RowLevelPolicySet<?> policySet) {
            Class<?> entityClass = policySet.entityClass();
            RowLevelResource annotation = entityClass.getAnnotation(RowLevelResource.class);

            if (annotation == null) {
                throw new IllegalStateException(
                        "%s declares policies for %s, which is not annotated @RowLevelResource".formatted(
                                policySet.getClass().getName(), entityClass.getName()));
            }
            if (!annotation.value().equals(policySet.resource())) {
                throw new IllegalStateException(
                        "%s is annotated @RowLevelResource(\"%s\") but %s says the resource is \"%s\"".formatted(
                                entityClass.getName(), annotation.value(),
                                policySet.getClass().getName(), policySet.resource()));
            }
            if (policySet.defaultScope() == null) {
                throw new IllegalStateException(
                        "%s must declare a defaultScope".formatted(policySet.getClass().getName()));
            }

            Map<String, FieldDescriptor> fields = new LinkedHashMap<>();
            for (FieldDescriptor field : policySet.fields()) {
                FieldDescriptor clash = fields.putIfAbsent(field.policyPath(), field);
                if (clash != null) {
                    throw new IllegalStateException(
                            "%s declares the field \"%s\" twice".formatted(
                                    policySet.getClass().getName(), field.policyPath()));
                }
            }
            return new Managed(policySet.resource(), entityClass, policySet, Map.copyOf(fields));
        }

        @SuppressWarnings("unchecked")
        public <T> RowLevelPolicySet<T> typedPolicySet() {
            return (RowLevelPolicySet<T>) policySet;
        }
    }
}
