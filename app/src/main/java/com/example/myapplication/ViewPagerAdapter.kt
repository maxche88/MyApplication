package com.example.myapplication

import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.viewpager2.adapter.FragmentStateAdapter

class ViewPagerAdapter(fragmentActivity: FragmentActivity) : FragmentStateAdapter(fragmentActivity) {

    // Список фрагментов для вкладок
    private val fragments = listOf(
        HomeFragment(),
        ChatFragment(),
        SettingsFragment()
    )

    // Заголовки вкладок
    private val titles = listOf(
        "Главная",
        "Чат",
        "Настройки"
    )

    override fun getItemCount(): Int = fragments.size

    override fun createFragment(position: Int): Fragment = fragments[position]

    // Получение заголовка (для связи с TabLayout)
    fun getTitle(position: Int): String = titles[position]
}