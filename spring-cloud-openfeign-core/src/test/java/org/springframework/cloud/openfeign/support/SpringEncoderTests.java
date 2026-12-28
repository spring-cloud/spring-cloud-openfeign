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

package org.springframework.cloud.openfeign.support;

import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

import feign.RequestTemplate;
import feign.codec.EncodeException;
import feign.codec.Encoder;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.cloud.openfeign.FeignClientFactory;
import org.springframework.cloud.openfeign.encoding.HttpEncoding;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.HttpOutputMessage;
import org.springframework.http.MediaType;
import org.springframework.http.converter.AbstractGenericHttpMessageConverter;
import org.springframework.http.converter.GenericHttpMessageConverter;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.http.converter.HttpMessageNotWritableException;
import org.springframework.http.converter.ResourceHttpMessageConverter;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpHeaders.ACCEPT;
import static org.springframework.http.HttpHeaders.CONTENT_LENGTH;
import static org.springframework.http.HttpHeaders.CONTENT_TYPE;
import static org.springframework.http.MediaType.APPLICATION_FORM_URLENCODED_VALUE;
import static org.springframework.http.MediaType.APPLICATION_OCTET_STREAM_VALUE;
import static org.springframework.http.MediaType.MULTIPART_FORM_DATA_VALUE;
import static org.springframework.http.MediaType.TEXT_PLAIN_VALUE;

/**
 * @author Spencer Gibb
 * @author Olga Maciaszek-Sharma
 * @author Ahmad Mozafarnia
 * @author Can Bezmen
 * @author Szymon Linowski
 */
@SpringBootTest(classes = SpringEncoderTests.Application.class, webEnvironment = WebEnvironment.RANDOM_PORT,
		value = { "spring.application.name=springencodertest", "spring.jmx.enabled=false" })
@DirtiesContext
class SpringEncoderTests {

	@Autowired
	private FeignClientFactory context;

	@Autowired
	@Qualifier("myHttpMessageConverter")
	private HttpMessageConverter<?> myConverter;

	@Autowired
	private ApplicationContext applicationContext;

	@Autowired
	@Qualifier("myGenericHttpMessageConverter")
	private GenericHttpMessageConverter<?> myGenericConverter;

	@Test
	void testCustomHttpMessageConverter() {
		Encoder encoder = this.context.getInstance("foo", Encoder.class);
		assertThat(encoder).isNotNull();
		RequestTemplate request = new RequestTemplate();

		encoder.encode("hi", MyType.class, request);

		Collection<String> contentTypeHeader = request.headers().get("Content-Type");
		assertThat(contentTypeHeader).as("missing content type header")
			.isNotNull()
			.as("missing content type header")
			.isNotEmpty();

		String header = contentTypeHeader.iterator().next();
		assertThat(header).as("content type header is wrong").isEqualTo("application/mytype");

		assertThat(request.requestCharset()).as("request charset is null")
			.isNotNull()
			.as("request charset is wrong")
			.isEqualTo(StandardCharsets.UTF_8);
	}

	// gh-225
	@Test
	void testCustomGenericHttpMessageConverter() {
		Encoder encoder = this.context.getInstance("foo", Encoder.class);
		assertThat(encoder).isNotNull();
		RequestTemplate request = new RequestTemplate();

		ParameterizedTypeReference<List<String>> stringListType = new ParameterizedTypeReference<>() {
		};

		request.header(HttpEncoding.CONTENT_TYPE, "application/mygenerictype");
		encoder.encode(Collections.singletonList("hi"), stringListType.getType(), request);

		Collection<String> contentTypeHeader = request.headers().get("Content-Type");
		assertThat(contentTypeHeader).as("missing content type header")
			.isNotNull()
			.as("missing content type header")
			.isNotEmpty();

		String header = contentTypeHeader.iterator().next();
		assertThat(header).as("content type header is wrong").isEqualTo("application/mygenerictype");

		assertThat(request.requestCharset()).as("request charset is null")
			.isNotNull()
			.as("request charset is wrong")
			.isEqualTo(StandardCharsets.UTF_8);
	}

	@Test
	void testBinaryData() {
		Encoder encoder = this.context.getInstance("foo", Encoder.class);
		assertThat(encoder).isNotNull();

		RequestTemplate request = new RequestTemplate();

		encoder.encode("hi".getBytes(), null, request);

		assertThat(((List) request.headers().get(CONTENT_TYPE)).get(0)).as("Request Content-Type is not octet-stream")
			.isEqualTo(APPLICATION_OCTET_STREAM_VALUE);
	}

	@Test
	void testMultipartFile1() {
		Encoder encoder = this.context.getInstance("foo", Encoder.class);
		assertThat(encoder).isNotNull();
		RequestTemplate request = new RequestTemplate();

		MultipartFile multipartFile = new MockMultipartFile("test_multipart_file", "hi".getBytes());

		Assertions.assertThatExceptionOfType(EncodeException.class)
			.isThrownBy(() -> encoder.encode(multipartFile, MultipartFile.class, request));
	}

	// gh-105, gh-107
	@Test
	void testMultipartFile2() {
		Encoder encoder = this.context.getInstance("foo", Encoder.class);
		assertThat(encoder).isNotNull();
		RequestTemplate request = new RequestTemplate();
		request.header(ACCEPT, MediaType.MULTIPART_FORM_DATA_VALUE);
		request.header(CONTENT_TYPE, MediaType.MULTIPART_FORM_DATA_VALUE);

		MultipartFile multipartFile = new MockMultipartFile("test_multipart_file", "hi".getBytes());
		encoder.encode(multipartFile, MultipartFile.class, request);

		assertThat((String) ((List) request.headers().get(CONTENT_TYPE)).get(0))
			.as("Request Content-Type is not multipart/form-data")
			.contains("multipart/form-data; charset=UTF-8; boundary=");
		assertThat(request.headers().get(CONTENT_TYPE)).as("There is more than one Content-Type request header")
			.hasSize(1);
		assertThat(((List) request.headers().get(ACCEPT)).get(0)).as("Request Accept header is not multipart/form-data")
			.isEqualTo(MULTIPART_FORM_DATA_VALUE);
		assertThat(((List) request.headers().get(CONTENT_LENGTH)).get(0))
			.as("Request Content-Length is not equal to 186")
			.isEqualTo("186");
		assertThat(new String(request.body())).as("Body content cannot be decoded").contains("hi");
	}

	@Test
	void testFromURLEncodedValue() {
		Encoder encoder = context.getInstance("formUrlEncoded", Encoder.class);
		assertThat(encoder).isNotNull();
		RequestTemplate request = new RequestTemplate();
		request.header(CONTENT_TYPE, APPLICATION_FORM_URLENCODED_VALUE);
		String body = "test";
		encoder.encode(body, String.class, request);
		assertThat(new String(request.body())).as("Body content cannot be decoded").contains(body);
	}

	@Test
	void testFormUrlEncodedWithCharset() {
		Encoder encoder = context.getInstance("formUrlEncoded", Encoder.class);
		assertThat(encoder).isNotNull();
		RequestTemplate request = new RequestTemplate();
		request.header(CONTENT_TYPE, APPLICATION_FORM_URLENCODED_VALUE + ";charset=ISO-8859-1");
		MyType body = new MyType();
		body.setValue("\u00e9 &");

		encoder.encode(body, MyType.class, request);

		assertThat(new String(request.body())).isEqualTo("value=%E9+%26");
		assertThat(request.headers().get(CONTENT_TYPE)).singleElement()
			.extracting(MediaType::parseMediaType)
			.isEqualTo(new MediaType(MediaType.APPLICATION_FORM_URLENCODED, StandardCharsets.ISO_8859_1));
	}

	@Test
	void testFormUrlEncodedResourceWithCharset() {
		Encoder encoder = context.getInstance("formUrlEncoded", Encoder.class);
		assertThat(encoder).isNotNull();
		RequestTemplate request = new RequestTemplate();
		request.header(CONTENT_TYPE, APPLICATION_FORM_URLENCODED_VALUE + ";charset=ISO-8859-1");

		// the form encoder would send an empty body
		encoder.encode(new ByteArrayResource("value=%E9+%26".getBytes()), Resource.class, request);

		assertThat(new String(request.body())).isEqualTo("value=%E9+%26");
	}

	@Test
	void testNoCharsetForBinaryFiles() {
		Encoder encoder = context.getInstance("test", Encoder.class);
		assertThat(encoder).isNotNull();
		RequestTemplate request = new RequestTemplate();
		request.header(CONTENT_TYPE, APPLICATION_OCTET_STREAM_VALUE);
		Resource resource = applicationContext.getResource("classpath:dummy.pdf");

		encoder.encode(resource, Resource.class, request);

		assertThat(request.requestBody().getEncoding()).isEmpty();
	}

	@Test
	void testUTF8CharsetForTextFiles() {
		Encoder encoder = context.getInstance("test", Encoder.class);
		assertThat(encoder).isNotNull();
		RequestTemplate request = new RequestTemplate();
		request.header(CONTENT_TYPE, TEXT_PLAIN_VALUE);
		String test = "test";

		encoder.encode(test, String.class, request);

		assertThat(request.requestBody().getEncoding().get().name()).isEqualTo("UTF-8");
	}

	protected interface TestClient {

	}

	protected static class MyType {

		private String value;

		public String getValue() {
			return this.value;
		}

		public void setValue(String value) {
			this.value = value;
		}

	}

	@Configuration(proxyBeanMethods = false)
	@EnableAutoConfiguration
	@RestController
	protected static class Application implements TestClient {

		@Bean
		HttpMessageConverter<?> myHttpMessageConverter() {
			return new MyHttpMessageConverter();
		}

		@Bean
		ResourceHttpMessageConverter resourceHttpMessageConverter() {
			return new ResourceHttpMessageConverter();
		}

		@Bean
		GenericHttpMessageConverter<?> myGenericHttpMessageConverter() {
			return new MyGenericHttpMessageConverter();
		}

		private static class MyHttpMessageConverter extends AbstractGenericHttpMessageConverter<Object>
				implements Ordered {

			MyHttpMessageConverter() {
				super(new MediaType("application", "mytype"));
			}

			@Override
			public int getOrder() {
				return Ordered.HIGHEST_PRECEDENCE;
			}

			@Override
			protected boolean supports(Class<?> clazz) {
				return false;
			}

			@Override
			public boolean canRead(Class<?> clazz, MediaType mediaType) {
				return true;
			}

			@Override
			public boolean canWrite(Class<?> clazz, MediaType mediaType) {
				return clazz == String.class;
			}

			@Override
			protected void writeInternal(Object o, Type type, HttpOutputMessage outputMessage)
					throws HttpMessageNotWritableException {

			}

			@Override
			protected Object readInternal(Class<?> clazz, HttpInputMessage inputMessage)
					throws HttpMessageNotReadableException {
				return null;
			}

			@Override
			public Object read(Type type, Class<?> contextClass, HttpInputMessage inputMessage)
					throws HttpMessageNotReadableException {
				return null;
			}

		}

		private static class MyGenericHttpMessageConverter extends AbstractGenericHttpMessageConverter<Object> {

			MyGenericHttpMessageConverter() {
				super(new MediaType("application", "mygenerictype"));
			}

			private boolean isStringList(Type type) {
				if (type instanceof ParameterizedType parameterizedType) {
					return parameterizedType.getRawType() == List.class
							&& parameterizedType.getActualTypeArguments()[0] == String.class;
				}
				else {
					return false;
				}
			}

			@Override
			protected boolean supports(Class<?> clazz) {
				return clazz == List.class;
			}

			@Override
			public boolean canWrite(Type type, Class<?> clazz, MediaType mediaType) {
				return canWrite(mediaType) && isStringList(type);
			}

			@Override
			public boolean canRead(Type type, Class<?> contextClass, MediaType mediaType) {
				return canRead(mediaType) && isStringList(type);
			}

			@Override
			protected void writeInternal(Object o, Type type, HttpOutputMessage outputMessage)
					throws HttpMessageNotWritableException {

			}

			@Override
			public Object read(Type type, Class<?> contextClass, HttpInputMessage inputMessage)
					throws HttpMessageNotReadableException {
				return null;
			}

			@Override
			protected Object readInternal(Class<?> clazz, HttpInputMessage inputMessage)
					throws HttpMessageNotReadableException {
				return null;
			}

		}

	}

}
