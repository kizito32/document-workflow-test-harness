function fn() {
  // Set by the Java runners: embedded server on a random port, or an external deployment
  var baseUrl = karate.properties['harness.baseUrl'] || 'http://localhost:8080';
  karate.configure('connectTimeout', 5000);
  karate.configure('readTimeout', 15000);
  return { baseUrl: baseUrl };
}
