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

package org.springframework.cloud.openfeign.loadbalancer;

import feign.Client;

import org.springframework.cloud.openfeign.FeignClientFactoryBean;

/**
 * A load-balancing {@link Client} that wraps an underlying {@link Client} delegate.
 * Implementations are unwrapped by {@link FeignClientFactoryBean} when an explicit URL is
 * configured on {@code @FeignClient} and load balancing is bypassed.
 *
 * @author Divyansh Kumar
 */
public interface FeignLoadBalancerClient extends Client {

	/**
	 * Returns the underlying {@link Client} delegate.
	 * @return the delegate {@link Client}
	 */
	Client getDelegate();

}
