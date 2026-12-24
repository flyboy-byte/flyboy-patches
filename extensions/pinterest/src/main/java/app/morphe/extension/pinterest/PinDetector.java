/*
 * Copyright 2026 browzomje
 * https://github.com/browzomje/browzomje-patches (GPL-3.0, commit 1f8e480).
 * Modified for Flyboy Patches: standalone pure-Java sponsored & AI-labeled Pin filter
 * using Gson @SerializedName values (survives R8 field renaming across Pinterest builds).
 */
package app.morphe.extension.pinterest;

import java.lang.annotation.Annotation;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Detects and removes sponsored (promoted/ad) Pins and AI-labeled Pins from Pinterest feed
 * response wrappers and lists. Reads JSON field names from @SerializedName values so it survives
 * R8 renaming. Every method fails open.
 */
@SuppressWarnings("unused")
public final class PinDetector {
    private static final Set<String> BOOLEAN_AD_MARKERS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "is_promoted", "is_active_ad", "is_cpc_ad", "is_third_party_ad",
            "is_downstream_promotion", "promoted_is_lead_ad"
    )));
    private static final Set<String> STRING_AD_MARKERS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "ad_destination_url", "pin_promotion_id", "pin_promotion_id_reformatted",
            "promoted_android_deep_link"
    )));
    private static final Set<String> OBJECT_AD_MARKERS = Collections.singleton("ad_data");

    private static final Map<Class<?>, List<Field>> AD_MARKER_CACHE = new ConcurrentHashMap<>();
    private static final Map<Class<?>, Map<String, Field>> FIELD_INDEX_CACHE = new ConcurrentHashMap<>();
    private static final Map<Class<?>, Method> ANNOTATION_VALUE_CACHE = new ConcurrentHashMap<>();
    private static final List<Field> NO_MARKERS = Collections.emptyList();

    private PinDetector() {}

    /** Removes sponsored and AI-labeled Pins from a feed response object's List fields in place. */
    public static void filterFeed(Object feedPage) {
        if (feedPage == null) return;
        try {
            Class<?> owner = feedPage.getClass();
            while (owner != null && !owner.getName().startsWith("java.")) {
                for (Field field : owner.getDeclaredFields()) {
                    if (!List.class.isAssignableFrom(field.getType())) continue;
                    field.setAccessible(true);
                    Object value = field.get(feedPage);
                    if (value instanceof List<?>) filterListInPlace((List<?>) value);
                }
                owner = owner.getSuperclass();
            }
        } catch (Throwable ignored) {
            // Fail open.
        }
    }

    /** Removes sponsored and AI-labeled Pins from a mutable List in place. */
    public static void filterList(Object maybeList) {
        if (!(maybeList instanceof List<?>)) return;
        try {
            filterListInPlace((List<?>) maybeList);
        } catch (Throwable ignored) {
            // Fail open.
        }
    }

    /** Returns a filtered copy of [list] for setter hooks that expect an immutable/fresh list. */
    public static List<?> filterCopy(List<?> list) {
        if (list == null || list.isEmpty()) return list;
        try {
            List<Object> kept = new ArrayList<>(list.size());
            boolean changed = false;
            for (Object item : list) {
                if (shouldDrop(item)) {
                    changed = true;
                    continue;
                }
                kept.add(item);
            }
            return changed ? kept : list;
        } catch (Throwable ignored) {
            return list;
        }
    }

    private static void filterListInPlace(List<?> list) {
        if (list.isEmpty()) return;
        Iterator<?> it = list.iterator();
        while (it.hasNext()) {
            if (shouldDrop(it.next())) {
                it.remove();
            }
        }
    }

    static boolean shouldDrop(Object model) {
        if (model == null) return false;
        if (isViewerOwned(model)) return false;
        return isAd(model) || isAiLabeledPin(model);
    }

    static boolean isViewerOwned(Object model) {
        return Boolean.TRUE.equals(fieldValue(model, "is_owned_by_viewer"));
    }

    static boolean isAd(Object model) {
        for (Field field : adMarkersFor(model.getClass())) {
            try {
                if (isTruthyMarker(field.get(model))) return true;
            } catch (Throwable ignored) {
                // Keep checking remaining markers.
            }
        }
        if (model instanceof Map<?, ?>) {
            Map<?, ?> map = (Map<?, ?>) model;
            for (String key : BOOLEAN_AD_MARKERS) {
                if (Boolean.TRUE.equals(map.get(key))) return true;
            }
            for (String key : STRING_AD_MARKERS) {
                if (isTruthyMarker(map.get(key))) return true;
            }
            for (String key : OBJECT_AD_MARKERS) {
                if (isTruthyMarker(map.get(key))) return true;
            }
        }
        return false;
    }

    static boolean isAiLabeledPin(Object model) {
        Object type = fieldValue(model, "digital_media_source_type");
        if (type instanceof Enum<?>) {
            String name = ((Enum<?>) type).name();
            if (name.endsWith("TRAINED_ALGORITHMIC_MEDIA") || "SYNTHETIC_PERFORMER".equals(name)) {
                return true;
            }
        } else if (type instanceof String) {
            String name = (String) type;
            if (name.endsWith("TRAINED_ALGORITHMIC_MEDIA") || "SYNTHETIC_PERFORMER".equals(name)) {
                return true;
            }
        }
        Object label = fieldValue(model, "digital_media_source_type_label");
        if (label instanceof String && !((String) label).trim().isEmpty()) return true;
        Object disclosures = fieldValue(model, "ai_disclosures");
        return disclosures instanceof List<?>
                && (((List<?>) disclosures).contains(1) || ((List<?>) disclosures).contains(2));
    }

    private static boolean isTruthyMarker(Object value) {
        if (value == null) return false;
        if (value instanceof Boolean) return (Boolean) value;
        if (value instanceof String) return !((String) value).trim().isEmpty();
        if (value instanceof Collection<?>) return !((Collection<?>) value).isEmpty();
        if (value instanceof Map<?, ?>) return !((Map<?, ?>) value).isEmpty();
        return true;
    }

    private static List<Field> adMarkersFor(Class<?> clazz) {
        List<Field> cached = AD_MARKER_CACHE.get(clazz);
        if (cached != null) return cached;
        List<Field> found = new ArrayList<>();
        try {
            Class<?> current = clazz;
            while (current != null && !current.getName().startsWith("java.")) {
                for (Field field : current.getDeclaredFields()) {
                    String name = serializedNameOf(field);
                    if (name == null) continue;
                    if (BOOLEAN_AD_MARKERS.contains(name)
                            || STRING_AD_MARKERS.contains(name)
                            || OBJECT_AD_MARKERS.contains(name)) {
                        field.setAccessible(true);
                        found.add(field);
                    }
                }
                current = current.getSuperclass();
            }
        } catch (Throwable ignored) {
            // Fail open.
        }
        List<Field> result = found.isEmpty() ? NO_MARKERS : Collections.unmodifiableList(found);
        AD_MARKER_CACHE.put(clazz, result);
        return result;
    }

    private static Object fieldValue(Object model, String jsonName) {
        if (model == null) return null;
        if (model instanceof Map<?, ?>) return ((Map<?, ?>) model).get(jsonName);
        Field field = fieldIndexFor(model.getClass()).get(jsonName);
        if (field == null) return null;
        try {
            return field.get(model);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Map<String, Field> fieldIndexFor(Class<?> clazz) {
        Map<String, Field> cached = FIELD_INDEX_CACHE.get(clazz);
        if (cached != null) return cached;
        Map<String, Field> index = new HashMap<>();
        try {
            Class<?> current = clazz;
            while (current != null && !current.getName().startsWith("java.")) {
                for (Field field : current.getDeclaredFields()) {
                    String name = serializedNameOf(field);
                    if (name != null && !index.containsKey(name)) {
                        field.setAccessible(true);
                        index.put(name, field);
                    }
                }
                current = current.getSuperclass();
            }
        } catch (Throwable ignored) {
            // Fail open.
        }
        Map<String, Field> result = Collections.unmodifiableMap(index);
        FIELD_INDEX_CACHE.put(clazz, result);
        return result;
    }

    private static String serializedNameOf(Field field) {
        for (Annotation annotation : field.getDeclaredAnnotations()) {
            Class<? extends Annotation> type = annotation.annotationType();
            Method valueMethod = ANNOTATION_VALUE_CACHE.get(type);
            if (valueMethod == null) {
                try {
                    valueMethod = type.getMethod("value");
                } catch (Throwable ignored) {
                    continue;
                }
                if (valueMethod.getReturnType() != String.class) continue;
                ANNOTATION_VALUE_CACHE.put(type, valueMethod);
            }
            try {
                Object val = valueMethod.invoke(annotation);
                if (val instanceof String) return (String) val;
            } catch (Throwable ignored) {
                // Ignore annotations whose value() throws.
            }
        }
        return null;
    }
}
