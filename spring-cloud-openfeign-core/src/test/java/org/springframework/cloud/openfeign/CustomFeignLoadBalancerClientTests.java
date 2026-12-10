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

package org.springframework.cloud.openfeign;

import java.io.IOException;
import java.lang.reflect.Field;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import feign.Client;
import feign.Feign;
import feign.Request;
import feign.Response;
import feign.Target;
import org.junit.jupiter.api.Test;

import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.cloud.client.DefaultServiceInstance;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.loadbalancer.DefaultRequest;
import org.springframework.cloud.client.loadbalancer.DefaultResponse;
import org.springframework.cloud.client.loadbalancer.LoadBalancerClient;
import org.springframework.cloud.client.loadbalancer.LoadBalancerLifecycle;
import org.springframework.cloud.client.loadbalancer.LoadBalancerProperties;
import org.springframework.cloud.client.loadbalancer.RequestDataContext;
import org.springframework.cloud.loadbalancer.support.LoadBalancerClientFactory;
import org.springframework.cloud.openfeign.loadbalancer.AbstractLoadBalancerClient;
import org.springframework.cloud.openfeign.loadbalancer.FeignBlockingLoadBalancerClient;
import org.springframework.cloud.openfeign.loadbalancer.FeignLoadBalancerClient;
import org.springframework.cloud.openfeign.loadbalancer.LoadBalancerFeignRequestTransformer;
import org.springframework.cloud.openfeign.loadbalancer.RetryableFeignBlockingLoadBalancerClient;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.util.ReflectionUtils;
import org.springframework.web.bind.annotation.GetMapping;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Tests for custom {@link FeignLoadBalancerClient} and {@link AbstractLoadBalancerClient}
 * implementations.
 *
 * @author Divyansh Kumar
 */
class CustomFeignLoadBalancerClientTests {

	@Test
	void builtInLoadBalancerClientsShouldImplementFeignLoadBalancerClient() {
		assertThat(FeignLoadBalancerClient.class).isAssignableFrom(FeignBlockingLoadBalancerClient.class);
		assertThat(AbstractLoadBalancerClient.class).isAssignableFrom(FeignBlockingLoadBalancerClient.class);
		assertThat(FeignLoadBalancerClient.class).isAssignableFrom(RetryableFeignBlockingLoadBalancerClient.class);
		assertThat(AbstractLoadBalancerClient.class).isAssignableFrom(RetryableFeignBlockingLoadBalancerClient.class);
	}

	@Test
	void shouldUnwrapCustomFeignLoadBalancerClientForUrlFeignClientAndKeepForLoadBalancedClient() throws IOException {
		Client delegate = mock(Client.class);
		when(delegate.execute(any(), any())).thenAnswer(invocation -> okResponse(invocation.getArgument(0)));
		CustomInterfaceLoadBalancerClient customClient = new CustomInterfaceLoadBalancerClient(delegate);

		try (ConfigurableApplicationContext context = new SpringApplicationBuilder().web(WebApplicationType.NONE)
			.properties("spring.application.name=custom-lb-interface-test",
					"spring.cloud.openfeign.circuitbreaker.enabled=false")
			.sources(InterfaceClientConfig.class)
			.initializers(ctx -> ctx.getBeanFactory().registerSingleton("feignClient", customClient))
			.run()) {

			assertThat(context.getBeansOfType(FeignBlockingLoadBalancerClient.class)).isEmpty();
			assertThat(context.getBeansOfType(RetryableFeignBlockingLoadBalancerClient.class)).isEmpty();

			UrlServiceClient urlClient = context.getBean(UrlServiceClient.class);
			LoadBalancedServiceClient lbClient = context.getBean(LoadBalancedServiceClient.class);

			CapturingTargeter targeter = context.getBean(CapturingTargeter.class);
			assertThat(targeter.clientFor("lb-service")).isSameAs(customClient);
			assertThat(targeter.clientFor("url-service")).isSameAs(delegate);

			assertThat(urlClient.hello()).isEqualTo("ok");
			assertThat(customClient.executions.get()).isZero();

			assertThat(lbClient.hello()).isEqualTo("ok");
			assertThat(customClient.executions.get()).isEqualTo(1);
			verify(delegate, times(2)).execute(any(), any());
		}
	}

	@Test
	void shouldUnwrapCustomAbstractLoadBalancerClientForUrlClientAndSupportLifecycleForLoadBalancedClient()
			throws IOException {
		Client delegate = mock(Client.class);
		when(delegate.execute(any(), any())).thenAnswer(invocation -> okResponse(invocation.getArgument(0)));

		LoadBalancerClient loadBalancerClient = mock(LoadBalancerClient.class);
		ServiceInstance instance = new DefaultServiceInstance("inst-1", "lb-service", "127.0.0.1", 8080, false);
		when(loadBalancerClient.choose(eq("lb-service"), any())).thenReturn(instance);
		when(loadBalancerClient.reconstructURI(eq(instance), any()))
			.thenReturn(URI.create("http://127.0.0.1:8080/hello"));

		LoadBalancerClientFactory loadBalancerClientFactory = mock(LoadBalancerClientFactory.class);
		when(loadBalancerClientFactory.getProperties("lb-service")).thenReturn(new LoadBalancerProperties());

		LoadBalancerFeignRequestTransformer transformer = (request, serviceInstance) -> Request.create(
				request.httpMethod(), request.url(),
				Collections.singletonMap("X-Instance", List.of(serviceInstance.getInstanceId())), request.body(),
				request.charset(), request.requestTemplate());

		CustomAbstractLoadBalancerClient customClient = new CustomAbstractLoadBalancerClient(delegate,
				loadBalancerClient, loadBalancerClientFactory, List.of(transformer));

		try (ConfigurableApplicationContext context = new SpringApplicationBuilder().web(WebApplicationType.NONE)
			.properties("spring.application.name=custom-lb-abstract-test",
					"spring.cloud.openfeign.circuitbreaker.enabled=false")
			.sources(AbstractClientConfig.class)
			.initializers(ctx -> ctx.getBeanFactory().registerSingleton("feignClient", customClient))
			.run()) {

			UrlServiceClient urlClient = context.getBean(UrlServiceClient.class);
			LoadBalancedServiceClient lbClient = context.getBean(LoadBalancedServiceClient.class);

			CapturingTargeter targeter = context.getBean(CapturingTargeter.class);
			assertThat(targeter.clientFor("lb-service")).isSameAs(customClient);
			assertThat(targeter.clientFor("url-service")).isSameAs(delegate);

			assertThat(urlClient.hello()).isEqualTo("ok");
			verify(loadBalancerClient, never()).choose(any(), any());

			assertThat(lbClient.hello()).isEqualTo("ok");
			verify(loadBalancerClient, times(1)).choose(eq("lb-service"), any());
			assertThat(customClient.lastTransformedRequest.headers()).containsKey("X-Instance");
		}
	}

	@Test
	void shouldUnwrapNestedFeignLoadBalancerClientsAndHandleCyclesOrNullDelegateSafely() {
		Client leafDelegate = mock(Client.class);
		FeignLoadBalancerClient inner = new CustomInterfaceLoadBalancerClient(leafDelegate);
		FeignLoadBalancerClient outer = new CustomInterfaceLoadBalancerClient(inner);

		assertThat(resolveClientForUrlTarget(outer)).isSameAs(leafDelegate);

		FeignLoadBalancerClient nullDelegateClient = new CustomInterfaceLoadBalancerClient(null);
		assertThat(resolveClientForUrlTarget(nullDelegateClient)).isSameAs(nullDelegateClient);

		SelfReferentialLoadBalancerClient cyclicClient = new SelfReferentialLoadBalancerClient();
		assertThat(resolveClientForUrlTarget(cyclicClient)).isSameAs(cyclicClient);
	}

	private static Client resolveClientForUrlTarget(Client registeredClient) {
		try (var context = new AnnotationConfigApplicationContext()) {
			context.register(FeignClientsConfiguration.class);
			context.registerBean(FeignClientFactory.class, () -> new FeignClientFactory());
			context.registerBean(FeignClientProperties.class, () -> new FeignClientProperties());
			CapturingTargeter targeter = new CapturingTargeter();
			context.registerBean(Targeter.class, () -> targeter);
			context.registerBean(Client.class, () -> registeredClient);
			context.refresh();

			FeignClientFactoryBean factoryBean = new FeignClientFactoryBean();
			factoryBean.setApplicationContext(context);
			factoryBean.setBeanFactory(context.getBeanFactory());
			factoryBean.setContextId("url-test");
			factoryBean.setName("url-test");
			factoryBean.setType(FeignClientFactoryTests.TestType.class);
			factoryBean.setPath("");
			factoryBean.setUrl("http://example.com");
			factoryBean.getTarget();

			return targeter.clientFor("url-test");
		}
	}

	private static Response okResponse(Request request) {
		return Response.builder()
			.status(200)
			.reason("OK")
			.request(request)
			.headers(Collections.emptyMap())
			.body("ok", StandardCharsets.UTF_8)
			.build();
	}

	@FeignClient(name = "lb-service")
	interface LoadBalancedServiceClient {

		@GetMapping("/hello")
		String hello();

	}

	@FeignClient(name = "url-service", url = "http://localhost:9999")
	interface UrlServiceClient {

		@GetMapping("/hello")
		String hello();

	}

	@Configuration(proxyBeanMethods = false)
	@EnableAutoConfiguration
	@EnableFeignClients(clients = { LoadBalancedServiceClient.class, UrlServiceClient.class })
	static class InterfaceClientConfig {

		@Bean
		CapturingTargeter feignTargeter() {
			return new CapturingTargeter();
		}

	}

	@Configuration(proxyBeanMethods = false)
	@Import(InterfaceClientConfig.class)
	static class AbstractClientConfig {

	}

	static class CustomInterfaceLoadBalancerClient implements FeignLoadBalancerClient {

		private final Client delegate;

		private final AtomicInteger executions = new AtomicInteger();

		CustomInterfaceLoadBalancerClient(Client delegate) {
			this.delegate = delegate;
		}

		@Override
		public Response execute(Request request, Request.Options options) throws IOException {
			executions.incrementAndGet();
			return delegate.execute(request, options);
		}

		@Override
		public Client getDelegate() {
			return delegate;
		}

	}

	static class CustomAbstractLoadBalancerClient extends AbstractLoadBalancerClient<RequestDataContext> {

		private Request lastTransformedRequest;

		CustomAbstractLoadBalancerClient(Client delegate, LoadBalancerClient loadBalancerClient,
				LoadBalancerClientFactory loadBalancerClientFactory,
				List<LoadBalancerFeignRequestTransformer> transformers) {
			super(delegate, loadBalancerClient, loadBalancerClientFactory, transformers);
		}

		@Override
		public Response execute(Request request, Request.Options options) throws IOException {
			URI originalUri = URI.create(request.url());
			String serviceId = originalUri.getHost();
			String hint = getHint(serviceId);
			DefaultRequest<RequestDataContext> lbRequest = new DefaultRequest<>(new RequestDataContext(null, hint));
			ServiceInstance instance = loadBalancerClient.choose(serviceId, lbRequest);
			String reconstructedUrl = loadBalancerClient.reconstructURI(instance, originalUri).toString();
			Request newRequest = buildRequest(request, reconstructedUrl, instance);
			this.lastTransformedRequest = newRequest;
			org.springframework.cloud.client.loadbalancer.Response<ServiceInstance> lbResponse = new DefaultResponse(
					instance);
			Set<LoadBalancerLifecycle> processors = Collections.emptySet();
			return executeWithLoadBalancerLifecycleProcessing(options, newRequest, lbRequest, lbResponse, processors,
					true);
		}

	}

	static class SelfReferentialLoadBalancerClient implements FeignLoadBalancerClient {

		@Override
		public Response execute(Request request, Request.Options options) {
			throw new UnsupportedOperationException();
		}

		@Override
		public Client getDelegate() {
			return this;
		}

	}

	static class CapturingTargeter implements Targeter {

		private final Map<String, Client> capturedClients = new ConcurrentHashMap<>();

		@Override
		public <T> T target(FeignClientFactoryBean factory, Feign.Builder feign, FeignClientFactory context,
				Target.HardCodedTarget<T> target) {
			Field field = ReflectionUtils.findField(Feign.Builder.class, "client");
			ReflectionUtils.makeAccessible(field);
			Client client = (Client) ReflectionUtils.getField(field, feign);
			capturedClients.put(target.name(), client);
			return feign.target(target);
		}

		Client clientFor(String name) {
			return capturedClients.get(name);
		}

	}

}
