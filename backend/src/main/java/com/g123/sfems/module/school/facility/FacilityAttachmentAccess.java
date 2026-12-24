package com.g123.sfems.module.school.facility;

import com.g123.sfems.module.catalog.base.CatalogService;
import com.g123.sfems.shared.data.RecordAccess;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Quyền đọc, ghi tệp đính kèm của cơ sở, khối nhà, phòng theo quyền trên chính bản ghi đó. */
@Configuration
public class FacilityAttachmentAccess {

    @Bean
    RecordAccess campusAttachmentAccess(CampusService campuses) {
        return access("campuses", campuses);
    }

    @Bean
    RecordAccess buildingAttachmentAccess(BuildingService buildings) {
        return access("buildings", buildings);
    }

    @Bean
    RecordAccess roomAttachmentAccess(RoomService rooms) {
        return access("rooms", rooms);
    }

    private static RecordAccess access(String resource, CatalogService<?, ?, ?> service) {
        return new RecordAccess() {
            @Override
            public String resource() {
                return resource;
            }

            @Override
            public void checkReadable(Long id) {
                service.get(id);
            }

            @Override
            public void checkWritable(Long id) {
                service.getWritable(id);
            }
        };
    }
}
