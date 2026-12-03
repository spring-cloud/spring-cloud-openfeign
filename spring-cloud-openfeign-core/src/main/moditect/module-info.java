/*
 * Copyright 2013-present the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

open module spring.cloud.openfeign.core {
	requires static com.fasterxml.jackson.annotation;
	requires transitive feign.core;
	requires transitive feign.form;
	requires transitive feign.form.spring;
	requires static feign.hc5;
	requires static feign.java11;
	requires static feign.micrometer;
	requires feign.slf4j;
	requires transitive jakarta.annotation;
	requires java.compiler;
	requires java.desktop;
	requires transitive java.net.http;
	requires static micrometer.core;
	requires static micrometer.observation;
	requires org.apache.commons.logging;
	requires static org.apache.httpcomponents.client5.httpclient5;
	requires static org.apache.httpcomponents.core5.httpcore5;
	requires spring.aop;
	requires transitive spring.beans;
	requires spring.boot;
	requires transitive spring.boot.autoconfigure;
	requires static spring.boot.data.commons;
	requires transitive spring.boot.http.converter;
	requires transitive spring.cloud.commons;
	requires transitive spring.cloud.context;
	requires static spring.cloud.loadbalancer;
	requires transitive spring.context;
	requires transitive spring.core;
	requires static spring.data.commons;
	requires static spring.hateoas;
	requires static spring.retry;
	requires static spring.security.core;
	requires static spring.security.oauth2.client;
	requires static spring.security.oauth2.core;
	requires transitive spring.web;
	requires static tools.jackson.core;
	requires static tools.jackson.databind;

	exports org.springframework.cloud.openfeign;
	exports org.springframework.cloud.openfeign.annotation;
	exports org.springframework.cloud.openfeign.aot;
	exports org.springframework.cloud.openfeign.clientconfig;
	exports org.springframework.cloud.openfeign.clientconfig.http2client;
	exports org.springframework.cloud.openfeign.encoding;
	exports org.springframework.cloud.openfeign.hateoas;
	exports org.springframework.cloud.openfeign.loadbalancer;
	exports org.springframework.cloud.openfeign.security;
	exports org.springframework.cloud.openfeign.support;
}
