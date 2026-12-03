---
layout: default
title: Languages
description: The languages Quil Keyboard supports, and a guide to typing each one.
---

# Languages

Quil Keyboard supports **{{ site.data.languages.size }} languages**. English is built in; the others, Bangla included, are free downloads from **Languages → More languages → Find languages** in the app, and can be removed again. Tap a language for a guide to typing it.

{% for region in site.data.regions %}
{% assign in_region = site.data.languages | where: "region", region %}
{% if in_region.size > 0 %}
## {{ region }}

| Language | How you type it | Included |
|---|---|---|
{% for l in in_region %}| [{% if l.name == l.native %}{{ l.name }}{% else %}{{ l.name }} ({{ l.native }}){% endif %}](languages/{{ l.id }}.html) | {{ l.typing }} | {% if l.builtin %}Built in{% else %}Download{% endif %} |
{% endfor %}
{% endif %}
{% endfor %}

## Phonetic typing

With a phonetic language you don't need a special keyboard. Spell the word as it sounds, using English letters, and Quil Keyboard turns it into the right script as you type. What you typed is always offered in the suggestion bar too, so you can mix in English words.

## Switching languages

Slide left or right on the space bar to switch between the languages you've turned on. The space bar shows the current language.

## Missing your language?

[Ask for it](https://github.com/{{ site.repository }}/issues), and say which layout or typing style you're used to.
