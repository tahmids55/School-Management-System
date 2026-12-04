package com.school.security;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.lang.reflect.Method;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Reflection architecture test proving every production controller handler method has {@link PreAuthorize}
 * either on the method itself or on its declaring controller class.
 */
class ControllerSecurityArchitectureTest {

    @Test
    void everyControllerMethod_hasPreAuthorizeOnMethodOrClass() throws ClassNotFoundException {
        ClassPathScanningCandidateComponentProvider scanner =
                new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(RestController.class));
        scanner.addIncludeFilter(new AnnotationTypeFilter(Controller.class));

        Set<BeanDefinition> candidates = scanner.findCandidateComponents("com.school");
        assertThat(candidates).isNotEmpty();

        List<String> missing = new ArrayList<>();
        int checkedMethods = 0;

        for (BeanDefinition candidate : candidates) {
            Class<?> controllerClass = Class.forName(candidate.getBeanClassName());
            if (isTestClass(controllerClass)) {
                continue;
            }
            PreAuthorize classAnnotation = AnnotatedElementUtils.findMergedAnnotation(
                    controllerClass, PreAuthorize.class);

            for (Method method : controllerClass.getDeclaredMethods()) {
                if (method.isSynthetic() || method.isBridge()) {
                    continue;
                }
                if (!AnnotatedElementUtils.hasAnnotation(method, RequestMapping.class)) {
                    continue;
                }
                checkedMethods++;
                PreAuthorize methodAnnotation = AnnotatedElementUtils.findMergedAnnotation(
                        method, PreAuthorize.class);
                PreAuthorize effective = methodAnnotation != null ? methodAnnotation : classAnnotation;
                if (effective == null || effective.value().isBlank()) {
                    missing.add(controllerClass.getSimpleName() + "#" + method.getName());
                }
            }
        }

        assertThat(checkedMethods).isGreaterThan(0);
        assertThat(missing)
                .as("Every controller handler method must declare @PreAuthorize on itself or its class")
                .isEmpty();
    }

    private static boolean isTestClass(Class<?> clazz) {
        if (clazz.getProtectionDomain() != null
                && clazz.getProtectionDomain().getCodeSource() != null) {
            URL location = clazz.getProtectionDomain().getCodeSource().getLocation();
            if (location != null && location.getPath().contains("test-classes")) {
                return true;
            }
        }
        return false;
    }
}
