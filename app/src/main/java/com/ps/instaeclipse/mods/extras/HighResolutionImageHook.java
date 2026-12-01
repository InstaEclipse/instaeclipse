package com.ps.instaeclipse.mods.extras;

import org.luckypray.dexkit.DexKitBridge;
import org.luckypray.dexkit.query.FindClass;
import org.luckypray.dexkit.query.FindMethod;
import org.luckypray.dexkit.query.matchers.ClassMatcher;
import org.luckypray.dexkit.query.matchers.MethodMatcher;
import org.luckypray.dexkit.result.ClassData;
import org.luckypray.dexkit.result.MethodData;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.ps.instaeclipse.xposedcompat.XC_MethodHook;
import com.ps.instaeclipse.xposedcompat.XposedBridge;
import com.ps.instaeclipse.utils.core.DexKitCache;
import com.ps.instaeclipse.utils.feature.FeatureFlags;
import com.ps.instaeclipse.utils.feature.FeatureStatusTracker;
import com.ps.instaeclipse.utils.log.ModuleLog;
import com.ps.instaeclipse.utils.core.DexKitQueryCache;

/**
 * Load the largest image Instagram already offers.
 * <p>
 * Older IG builds expose a picker {@code static ExtendedImageUrl (Integer, List candidates, int)}.
 * IG 456+ replaces that with {@code getSizedImageTypedUrl(ImageInfo|Media, Context)} — the hook
 * then walks {@code candidates}/{@code image_versions2} on the source and returns the biggest
 * {@code ExtendedImageUrl}. Never invents CDN URLs.
 */
public final class HighResolutionImageHook {

    private static final String TAG = "(InstaEclipse | HighResImages): ";
    private static final String CACHE = "Extras_HighResImage_v3";
    private static final String IMAGE = "com.instagram.model.mediasize.ExtendedImageUrl";
    private static final String IMAGE_URL = "com.instagram.common.typedurl.ImageUrl";

    public void install(DexKitBridge bridge, ClassLoader cl) {
        List<Method> pickers = DexKitCache.isCacheValid() ? DexKitCache.loadMethods(CACHE, cl) : null;
        if (pickers == null || pickers.isEmpty()) {
            pickers = discoverPickers(bridge, cl);
            if (pickers.isEmpty()) {
                ModuleLog.line(TAG + "❌ image picker not found");
                return;
            }
            DexKitCache.saveMethods(CACHE, pickers);
        }
        Method width = null, height = null;
        try {
            Class<?> imageClass = cl.loadClass(IMAGE);
            width = imageClass.getMethod("getWidth");
            height = imageClass.getMethod("getHeight");
        } catch (Throwable missing) {
            try {
                Class<?> imageClass = cl.loadClass(IMAGE_URL);
                width = imageClass.getMethod("getWidth");
                height = imageClass.getMethod("getHeight");
            } catch (Throwable stillMissing) {
                ModuleLog.line(TAG + "❌ image size getters missing");
                return;
            }
        }
        final Method getWidth = width, getHeight = height;
        for (Method m : pickers) {
            final boolean listPicker = m.getParameterTypes().length == 3
                    && List.class.isAssignableFrom(m.getParameterTypes()[1]);
            final Class<?> resultType = m.getReturnType();
            XposedBridge.hookMethod(m, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam p) throws Throwable {
                    com.ps.instaeclipse.utils.core.JitGuard.tick(p.method);
                    if (!FeatureFlags.highResolutionImages) return;
                    if (p.hasThrowable()) return;
                    Object best;
                    if (listPicker) {
                        if (!(p.args[1] instanceof List)) return;
                        best = largest(resultType, (List<?>) p.args[1], getWidth, getHeight);
                    } else if (p.args.length > 0) {
                        best = largestFromSource(p.args[0], resultType, getWidth, getHeight);
                    } else {
                        return;
                    }
                    if (best != null) p.setResult(best);
                }
            });
        }
        FeatureStatusTracker.setHooked("highResolutionImages");
        ModuleLog.line(TAG + "✅ hooked " + pickers.size() + " picker(s)");
    }

    private static List<Method> discoverPickers(DexKitBridge bridge, ClassLoader cl) {
        Set<Method> pickers = new LinkedHashSet<>();
        // Legacy: (Integer, List, int) -> ExtendedImageUrl
        addMatching(bridge, cl, pickers, MethodMatcher.create()
                .returnType(IMAGE).paramTypes("java.lang.Integer", "java.util.List", "int"));
        if (!pickers.isEmpty()) return new ArrayList<>(pickers);

        // IG 456+: Kotlin keeps getSizedImageTypedUrl in metadata; bytecode names are obfuscated.
        // Prefer classes that mention that name, then any (…, Context) -> ExtendedImageUrl/ImageUrl.
        try {
            for (ClassData cd : DexKitQueryCache.findClass(bridge, FindClass.create()
                    .matcher(ClassMatcher.create().usingStrings("getSizedImageTypedUrl")))) {
                addMatching(bridge, cl, pickers, MethodMatcher.create()
                        .declaredClass(cd.getName()).returnType(IMAGE));
                addMatching(bridge, cl, pickers, MethodMatcher.create()
                        .declaredClass(cd.getName()).returnType(IMAGE_URL));
            }
        } catch (Throwable ignored) {}

        if (pickers.isEmpty()) {
            for (MethodData md : DexKitQueryCache.findMethod(bridge, FindMethod.create().matcher(
                    MethodMatcher.create().returnType(IMAGE)))) {
                try {
                    Method m = md.getMethodInstance(cl);
                    Class<?>[] p = m.getParameterTypes();
                    if (p.length >= 1 && android.content.Context.class.isAssignableFrom(p[p.length - 1])) {
                        pickers.add(m);
                    } else if (p.length == 3 && List.class.isAssignableFrom(p[1])) {
                        pickers.add(m);
                    }
                } catch (Throwable ignored) {}
            }
        }
        // Keep only overloads we can upgrade: list-picker or source+Context.
        List<Method> usable = new ArrayList<>();
        for (Method m : pickers) {
            Class<?>[] p = m.getParameterTypes();
            if (p.length == 3 && List.class.isAssignableFrom(p[1])) usable.add(m);
            else if (p.length >= 2 && android.content.Context.class.isAssignableFrom(p[p.length - 1])) usable.add(m);
            else if (p.length == 1) usable.add(m); // rare ImageInfo-only helper
        }
        return usable;
    }

    private static void addMatching(DexKitBridge bridge, ClassLoader cl, Set<Method> out, MethodMatcher matcher) {
        try {
            for (MethodData md : DexKitQueryCache.findMethod(bridge, FindMethod.create().matcher(matcher))) {
                try { out.add(md.getMethodInstance(cl)); } catch (Throwable ignored) {}
            }
        } catch (Throwable ignored) {}
    }

    private static Object largestFromSource(Object source, Class<?> resultType,
                                            Method getWidth, Method getHeight) {
        if (source == null) return null;
        List<?> candidates = findCandidateList(source, resultType, 0);
        return largest(resultType, candidates, getWidth, getHeight);
    }

    /** Walk a few levels for a List of image URL candidates (ImageInfo.candidates / image_versions2). */
    private static List<?> findCandidateList(Object obj, Class<?> resultType, int depth) {
        if (obj == null || depth > 3) return null;
        if (obj instanceof List<?> list) {
            for (Object item : list) {
                if (item != null && resultType.isInstance(item)) return list;
                break;
            }
        }
        for (Method m : com.ps.instaeclipse.utils.core.SafeReflect.methods(obj.getClass())) {
            if (m.getParameterCount() != 0) continue;
            if (!List.class.isAssignableFrom(m.getReturnType())) continue;
            try {
                m.setAccessible(true);
                Object v = m.invoke(obj);
                if (!(v instanceof List<?> list) || list.isEmpty()) continue;
                Object first = list.get(0);
                if (first != null && resultType.isInstance(first)) return list;
            } catch (Throwable ignored) {}
        }
        // Media → ImageInfo field/getter
        for (Method m : com.ps.instaeclipse.utils.core.SafeReflect.methods(obj.getClass())) {
            if (m.getParameterCount() != 0) continue;
            Class<?> rt = m.getReturnType();
            if (rt.isPrimitive() || rt == String.class || List.class.isAssignableFrom(rt)) continue;
            String name = rt.getName();
            if (!name.contains("ImageInfo") && !name.contains("mediasize")) continue;
            try {
                m.setAccessible(true);
                List<?> nested = findCandidateList(m.invoke(obj), resultType, depth + 1);
                if (nested != null) return nested;
            } catch (Throwable ignored) {}
        }
        return null;
    }

    private static Object largest(Class<?> resultType, List<?> candidates, Method getWidth, Method getHeight) {
        if (candidates == null || candidates.isEmpty()) return null;
        Object best = null;
        long area = 0;
        for (Object candidate : candidates) {
            if (candidate == null || !resultType.isInstance(candidate)) continue;
            try {
                Object w = getWidth.invoke(candidate), h = getHeight.invoke(candidate);
                if (!(w instanceof Number) || !(h instanceof Number)) continue;
                long x = ((Number) w).longValue(), y = ((Number) h).longValue();
                if (x <= 0 || y <= 0 || x > 65536 || y > 65536) continue;
                if (x * y > area) {
                    area = x * y;
                    best = candidate;
                }
            } catch (Throwable ignored) {}
        }
        return best;
    }
}
