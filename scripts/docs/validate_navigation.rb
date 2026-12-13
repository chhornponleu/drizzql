#!/usr/bin/env ruby

require "yaml"
require "pathname"

ROOT = Pathname.new(__dir__).join("../..").expand_path
DOCS = ROOT.join("docs")
NAVIGATION = YAML.load_file(DOCS.join("_data/navigation.yml"))

pages = {}
DOCS.glob("**/*.md").each do |path|
  next if path.to_s.include?("/vendor/")
  content = path.read
  match = content.match(/\A---\s*\n(.*?)\n---\s*\n/m)
  next unless match

  frontmatter = YAML.load(match[1]) || {}
  permalink = frontmatter["permalink"]
  next unless permalink

  route = permalink.to_s
  route += "/" unless route == "/" || route.end_with?(".html") || route.end_with?("/")
  if pages.key?(route)
    abort "Duplicate permalink #{route}: #{pages[route]} and #{path}"
  end
  pages[route] = {
    path: path,
    layout: frontmatter["layout"],
    status: frontmatter["status"],
    redirect_to: frontmatter["redirect_to"],
    sitemap: frontmatter.fetch("sitemap", true)
  }
end

seen = {}
NAVIGATION.each do |group|
  abort "Navigation group is missing title: #{group}" unless group["title"]
  abort "Navigation group is missing items: #{group["id"]}" unless group["items"]

  group["items"].each do |item|
    url = item["url"]
    abort "Navigation item is missing url: #{item}" unless url
    abort "Duplicate navigation URL #{url}" if seen[url]
    abort "Missing content page for navigation URL #{url}" unless pages[url]
    abort "Navigation URL #{url} points to a redirect page" if pages[url][:layout] == "redirect"
    seen[url] = true
  end
end

allowed_statuses = %w[supported limited unsupported deprecated planned]
pages.each do |url, page|
  next if page[:layout] == "redirect"
  next if url == "/404.html"
  next unless page[:layout] == "docs"
  status = page[:status]
  abort "Page #{url} has invalid or missing status #{status.inspect}" unless allowed_statuses.include?(status)
end

features = YAML.load_file(DOCS.join("_data/features.yml"))
feature_ids = {}
features.each do |feature|
  abort "Feature is missing id: #{feature}" unless feature["id"]
  abort "Duplicate feature id #{feature["id"]}" if feature_ids[feature["id"]]
  abort "Invalid feature status #{feature["status"].inspect}" unless allowed_statuses.include?(feature["status"])
  abort "Missing feature reference #{feature["reference"]}" unless pages[feature["reference"]]
  feature_ids[feature["id"]] = true
end

pages.each do |url, page|
  next if page[:layout] == "redirect"
  next if %w[/ /404.html].include?(url)
  next unless page[:sitemap]
  abort "Public page is not in navigation: #{url} (#{page[:path]})" unless seen[url]
end

pages.each_value do |page|
  next unless page[:redirect_to]
  target = page[:redirect_to]
  abort "Redirect in #{page[:path]} points to missing route #{target}" unless pages[target]
end

puts "Validated #{seen.length} navigation routes, #{features.length} feature records, and #{pages.length} source pages."
