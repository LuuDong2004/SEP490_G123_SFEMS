package com.g123.sfems.module.catalog.equipmentcatalog;

import com.g123.sfems.shared.web.ListParams;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * So tên thiết bị theo từ, bỏ dấu, hoa thường và dấu câu. Dùng chung cho kiểm tên lúc gõ và lúc lưu.
 * Cùng bộ từ là trùng, ví dụ "Bột Al" với "Al (Bột)". Giống từ ngưỡng {@link #SIMILAR} trở lên thì chỉ gợi ý.
 */
public final class CatalogNames {

    /** Ngưỡng gần giống, tính bằng hệ số Dice của hai bộ từ. "Bột nhôm Al" với "Al (Bột)" là 0,8. */
    public static final double SIMILAR = 0.5;

    private CatalogNames() {
    }

    /** Các từ của tên, đã bỏ dấu và dấu câu, không lặp. */
    public static Set<String> words(String name) {
        if (name == null) {
            return Set.of();
        }
        String plain = ListParams.fold(name).replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
        if (plain.isEmpty()) {
            return Set.of();
        }
        return new LinkedHashSet<>(Arrays.asList(plain.split(" ")));
    }

    /** Hai tên có cùng một bộ từ không. */
    public static boolean same(String a, String b) {
        Set<String> wa = words(a);
        return !wa.isEmpty() && wa.equals(words(b));
    }

    /** Hệ số Dice: 2 × số từ chung / tổng số từ. 1 là cùng bộ từ, 0 là không chung từ nào. */
    public static double similarity(Set<String> a, Set<String> b) {
        if (a.isEmpty() || b.isEmpty()) {
            return 0;
        }
        long common = a.stream().filter(b::contains).count();
        return 2.0 * common / (a.size() + b.size());
    }

    /** Các từ dùng để lọc sơ trong database. Bỏ từ một ký tự vì khớp gần như mọi tên, trừ khi tên chỉ có từ như vậy. */
    public static List<String> searchWords(Set<String> words) {
        List<String> longer = words.stream().filter(w -> w.length() >= 2).toList();
        return longer.isEmpty() ? List.copyOf(words) : longer;
    }
}
