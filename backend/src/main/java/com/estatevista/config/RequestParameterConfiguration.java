package com.estatevista.config;

import java.beans.PropertyEditorSupport;
import java.util.UUID;

import com.estatevista.common.validation.CanonicalUuid;

import org.springframework.format.FormatterRegistry;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@ControllerAdvice
class RequestParameterConfiguration implements WebMvcConfigurer {
    @Override
    public void addFormatters(FormatterRegistry registry) {
        registry.addConverter(String.class, UUID.class, value -> CanonicalUuid.parse(value.strip()));
    }

    @InitBinder
    void bindCanonicalUuids(WebDataBinder binder) {
        // DataBinder's built-in UUID editor otherwise takes precedence for scalar parameters.
        binder.registerCustomEditor(UUID.class, new PropertyEditorSupport() {
            @Override
            public void setAsText(String text) {
                setValue(CanonicalUuid.parse(text.strip()));
            }
        });
    }
}
