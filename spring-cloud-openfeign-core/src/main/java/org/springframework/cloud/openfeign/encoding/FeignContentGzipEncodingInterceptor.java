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

package org.springframework.cloud.openfeign.encoding;

import java.util.Collection;
import java.util.Map;

import feign.RequestTemplate;

import org.springframework.util.MimeTypeUtils;

/**
 * Enables the HTTP request payload compression by specifying the {@code Content-Encoding}
 * headers.
 *
 * @author Jakub Narloch
 * @author Dian Fu
 */
public class FeignContentGzipEncodingInterceptor extends BaseRequestInterceptor {

	/**
	 * Creates new instance of {@link FeignContentGzipEncodingInterceptor}.
	 * @param properties the encoding properties
	 */
	protected FeignContentGzipEncodingInterceptor(FeignClientEncodingProperties properties) {
		super(properties);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public void apply(RequestTemplate template) {

		if (requiresCompression(template)) {
			addHeader(template, HttpEncoding.CONTENT_ENCODING_HEADER, getContentEncodings());
		}
	}

	private String[] getContentEncodings() {
		if (getProperties().getContentEncodingTypes() == null
				|| getProperties().getContentEncodingTypes().length == 0) {

			throw new IllegalStateException("Invalid ContentEncodingTypes configuration");
		}

		return getProperties().getContentEncodingTypes();
	}

	/**
	 * Returns whether the request requires GZIP compression.
	 * @param template the request template
	 * @return true if request requires compression, false otherwise
	 */
	private boolean requiresCompression(RequestTemplate template) {

		final Map<String, Collection<String>> headers = template.headers();
		return contentLengthExceedThreshold(headers.get(HttpEncoding.CONTENT_LENGTH))
				&& matchesMimeType(headers.get(HttpEncoding.CONTENT_TYPE));
	}

	/**
	 * Returns whether the request content length exceed configured minimum size.
	 * @param contentLength the content length header value
	 * @return true if length is grater than minimum size, false otherwise
	 */
	private boolean contentLengthExceedThreshold(Collection<String> contentLength) {

		try {
			if (contentLength == null || contentLength.size() != 1) {
				return false;
			}

			final String strLen = contentLength.iterator().next();
			final long length = Long.parseLong(strLen);
			return length > getProperties().getMinRequestSize();
		}
		catch (NumberFormatException ex) {
			return false;
		}
	}

	/**
	 * Returns whether the content mime types matches the configured mime types.
	 * @param contentTypes the content types
	 * @return true if any specified content type matches the request content types
	 */
	private boolean matchesMimeType(Collection<String> contentTypes) {
		if (contentTypes == null || contentTypes.size() == 0) {
			return false;
		}

		String[] mimeTypes = getProperties().getMimeTypes();
		if (mimeTypes == null || mimeTypes.length == 0) {
			// no specific mime types has been set - matching everything
			return true;
		}

		for (String contentType : contentTypes) {
			for (String mimeType : mimeTypes) {
				if (isEquivalentMimeType(mimeType, contentType)) {
					return true;
				}
			}
		}

		return false;
	}

	private boolean isEquivalentMimeType(String mimeType, String contentType) {
		if (contentType.equals(mimeType)) {
			return true;
		}
		if (mimeType == null || mimeType.contains("=") != contentType.contains("=")) {
			return false;
		}
		if (!mimeType.contains(";") && !contentType.contains(";")
				&& !mimeType.trim().equalsIgnoreCase(contentType.trim())) {
			return false;
		}
		try {
			return MimeTypeUtils.parseMimeType(mimeType).equals(MimeTypeUtils.parseMimeType(contentType));
		}
		catch (IllegalArgumentException ex) {
			return false;
		}
	}

}
